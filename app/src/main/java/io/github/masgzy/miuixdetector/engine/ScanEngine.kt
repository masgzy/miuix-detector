package io.github.masgzy.miuixdetector.engine

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import io.github.masgzy.miuixdetector.data.AppScanResult
import io.github.masgzy.miuixdetector.data.Confidence
import io.github.masgzy.miuixdetector.data.ResultCache
import io.github.masgzy.miuixdetector.data.ScanConfig
import io.github.masgzy.miuixdetector.data.SignatureHit
import io.github.masgzy.miuixdetector.data.confidenceRank
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Orchestrates whole-device scans: enumerates installed packages, runs the byte scanner
 * over each APK, aggregates signature hits, and consults the result cache.
 *
 * Every app — including this detector itself — goes through the exact same path.
 * Nothing here (or anywhere in the engine) knows or special-cases any package name.
 */
class ScanEngine(private val context: Context, private val cache: ResultCache) {

    private val pm: PackageManager
        get() = context.packageManager

    data class ScanOutcome(val results: List<AppScanResult>)

    /**
     * Scans all installed packages that fall within the configured scope.
     * [onProgress] is invoked with (done, total, currentPackageLabel) before each app.
     * [onResult] is invoked once per scanned app (also from the IO thread).
     */
    suspend fun scanAll(
        config: ScanConfig,
        onProgress: (done: Int, total: Int, currentLabel: String) -> Unit,
        onResult: (result: AppScanResult, fromCache: Boolean) -> Unit,
    ): List<AppScanResult> = withContext(Dispatchers.IO) {
        val packages = try {
            pm.getInstalledPackages(0)
        } catch (e: Exception) {
            emptyList()
        }
        val targets = packages.filter { pi ->
            val appInfo = pi.applicationInfo ?: return@filter false
            config.includeSystem || (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) == 0
        }
        val results = ArrayList<AppScanResult>(targets.size)
        targets.forEachIndexed { index, pi ->
            currentCoroutineContext().ensureActive()
            onProgress(index, targets.size, pi.packageName)
            try {
                val (result, fromCache) = scanPackageInfo(pi, config, force = false)
                results += result
                onResult(result, fromCache)
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c
            } catch (t: Throwable) {
                results += errorResult(pi, t)
            }
        }
        onProgress(targets.size, targets.size, "")
        results
    }

    /** Rescans a single package, bypassing the cache. */
    suspend fun scanPackage(packageName: String, config: ScanConfig): AppScanResult =
        withContext(Dispatchers.IO) {
            val pi = pm.getPackageInfo(packageName, 0)
            scanPackageInfo(pi, config, force = true).first
        }

    private fun scanPackageInfo(pi: PackageInfo, config: ScanConfig, force: Boolean): Pair<AppScanResult, Boolean> {
        val startedAt = SystemClock.elapsedRealtime()
        val appInfo = requireNotNull(pi.applicationInfo) { "no applicationInfo for ${pi.packageName}" }
        val label = try {
            pm.getApplicationLabel(appInfo).toString().ifEmpty { pi.packageName }
        } catch (e: Exception) {
            pi.packageName
        }
        val versionCode = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else pi.versionCode.toLong()

        val key = ResultCache.keyFor(pi.packageName, versionCode, pi.lastUpdateTime, config.strategy)
        if (config.useCache && !force) {
            cache.get(key)?.let { return it to true }
        }

        val apkFiles = ArrayList<Pair<File, String>>(4)
        appInfo.sourceDir?.let { base -> apkFiles += File(base) to "base.apk" }
        appInfo.splitSourceDirs?.forEach { path -> apkFiles += File(path) to File(path).name }

        val raw = mutableListOf<RawHit>()
        val totalSize = apkFiles.sumOf { it.first.length() }
        for ((file, name) in apkFiles) {
            if (!file.canRead()) continue
            runCatching {
                ApkScanner.scanApk(file, name, config.strategy, isBase = name == "base.apk", out = raw)
            }
        }

        val hits = aggregate(raw)
        val confidence = when {
            hits.any { it.signatureId in Signatures.CONFIRMED_IDS } -> Confidence.CONFIRMED
            hits.isNotEmpty() -> Confidence.SUSPECTED
            else -> Confidence.NONE
        }

        val result = AppScanResult(
            packageName = pi.packageName,
            label = label,
            versionName = pi.versionName,
            versionCode = versionCode,
            isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
            confidence = confidence,
            hits = hits,
            apkPath = appInfo.sourceDir,
            apkSizeBytes = totalSize,
            splitCount = appInfo.splitSourceDirs?.size ?: 0,
            minSdk = appInfo.minSdkVersion,
            targetSdk = appInfo.targetSdkVersion,
            firstInstallTime = pi.firstInstallTime,
            lastUpdateTime = pi.lastUpdateTime,
            installer = installerOf(pi.packageName),
            scanMillis = SystemClock.elapsedRealtime() - startedAt,
        )
        if (config.useCache || force) {
            cache.put(key, result)
        }
        return result to false
    }

    private fun aggregate(raw: List<RawHit>): List<SignatureHit> {
        if (raw.isEmpty()) return emptyList()
        val grouped = raw.groupBy { it.signatureId }
        var hits = grouped.map { (id, list) ->
            SignatureHit(
                signatureId = id,
                total = list.sumOf { it.count },
                files = list.associate { it.fileLabel to it.count },
            )
        }
        val hasConfirmed = hits.any { it.signatureId in Signatures.CONFIRMED_IDS }
        if (hasConfirmed) {
            // The generic fragment counts would be inflated by the confirmed markers
            // themselves; keep only meaningful evidence for display.
            hits = hits.filter { it.signatureId != Signatures.ID_GENERIC }
        }
        return hits.sortedWith(compareBy { Signatures.rank(it.signatureId) })
    }

    private fun installerOf(packageName: String): String? = try {
        if (Build.VERSION.SDK_INT >= 30) {
            pm.getInstallSourceInfo(packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            pm.getInstallerPackageName(packageName)
        }
    } catch (e: Exception) {
        null
    }

    private fun errorResult(pi: PackageInfo, t: Throwable): AppScanResult = AppScanResult(
        packageName = pi.packageName,
        label = pi.applicationInfo?.let { runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() }
            ?: pi.packageName,
        versionName = pi.versionName,
        versionCode = 0L,
        isSystem = pi.applicationInfo?.let { it.flags and ApplicationInfo.FLAG_SYSTEM != 0 } ?: false,
        confidence = Confidence.NONE,
        hits = emptyList(),
        apkPath = pi.applicationInfo?.sourceDir,
        apkSizeBytes = 0L,
        splitCount = 0,
        minSdk = 0,
        targetSdk = 0,
        firstInstallTime = 0L,
        lastUpdateTime = 0L,
        installer = null,
        scanMillis = 0L,
    )
}
