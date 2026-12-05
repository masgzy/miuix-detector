package io.github.masgzy.miuixdetector.engine

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Build
import android.os.SystemClock
import io.github.masgzy.miuixdetector.data.AppScanResult
import io.github.masgzy.miuixdetector.data.Confidence
import io.github.masgzy.miuixdetector.data.ResultCache
import io.github.masgzy.miuixdetector.data.ScanConfig
import io.github.masgzy.miuixdetector.data.SignatureHit
import io.github.masgzy.miuixdetector.data.confidenceRank
import io.github.masgzy.miuixdetector.engine.Signatures.ID_COMPOSE_KEYS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicInteger

/**
 * Orchestrates whole-device scans: enumerates installed packages (or a selected
 * subset), feeds them through a worker pool (2-8 parallel jobs on Dispatchers.IO),
 * aggregates signature hits, and consults the result cache.
 *
 * The package list flows through a bounded [Channel] so that cancellation is
 * immediate: the producer checks activity before every send, every worker checks
 * it inside the byte scanner, and a cancelled scan throws out of the pipeline
 * without waiting for queued apps.
 *
 * Every app — including this detector itself — goes through the exact same path.
 * Nothing here (or anywhere in the engine) knows or special-cases any package name.
 */
class ScanEngine(private val context: Context, private val cache: ResultCache) {

    private val pm get() = context.packageManager

    data class ScanOutcome(val results: List<AppScanResult>)

    /**
     * Scans all installed apps, or only [packageFilter] when given.
     * @param onProgress invoked after each app with (done, total, packageName)
     * @param onResult invoked with each result and whether it came from the cache
     */
    suspend fun scanAll(
        config: ScanConfig,
        packageFilter: List<String>? = null,
        onProgress: (done: Int, total: Int, packageName: String) -> Unit,
        onResult: (result: AppScanResult, fromCache: Boolean) -> Unit,
    ): List<AppScanResult> = withContext(Dispatchers.IO) {
        val targets: List<PackageInfo> = if (packageFilter == null) {
            val installed = try {
                pm.getInstalledPackages(0)
            } catch (e: Exception) {
                emptyList()
            }.filter { pi ->
                val ai = pi.applicationInfo
                ai != null && (config.includeSystem || (ai.flags and ApplicationInfo.FLAG_SYSTEM) == 0)
            }
            // User apps are enqueued first: on a cold scan the rows the user
            // actually looks for stream in before the long tail of system apps.
            val (userApps, systemApps) = installed.partition {
                val flags = it.applicationInfo?.flags ?: 0
                (flags and ApplicationInfo.FLAG_SYSTEM) == 0
            }
            userApps + systemApps
        } else {
            packageFilter.mapNotNull { pkg ->
                runCatching { pm.getPackageInfo(pkg, 0) }.getOrNull()
            }
        }

        val total = targets.size
        if (total == 0) {
            onProgress(0, 0, "")
            return@withContext emptyList()
        }

        val done = AtomicInteger(0)
        val results = ArrayList<AppScanResult>(total)
        val work = Channel<PackageInfo>(8)
        val workers = minOf(Runtime.getRuntime().availableProcessors().coerceIn(2, 8), total)
        val dispatcher = Dispatchers.IO.limitedParallelism(workers)
        repeat(workers) {
            launch(dispatcher) {
                // One read buffer per worker, shared across every APK it scans.
                val buffer = ApkScanner.newBuffer()
                for (pi in work) {
                    val ctx = currentCoroutineContext()
                    try {
                        val (result, fromCache) = scanPackageInfo(pi, config, force = false, buffer = buffer) {
                            ctx.ensureActive()
                        }
                        synchronized(results) { results.add(result) }
                        onResult(result, fromCache)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        synchronized(results) { results.add(errorResult(pi, t)) }
                    }
                    onProgress(done.incrementAndGet(), total, pi.packageName)
                }
            }
        }

        try {
            for (pi in targets) {
                currentCoroutineContext().ensureActive()
                work.send(pi)
            }
            work.close()
            onProgress(total, total, "")
            results
        } catch (t: Throwable) {
            work.close(t)
            throw t
        }
    }

    /** Rescans a single package, bypassing the cache read (but refreshing its entry). */
    suspend fun scanPackage(packageName: String, config: ScanConfig): AppScanResult =
        withContext(Dispatchers.IO) {
            val ctx = currentCoroutineContext()
            val pi = pm.getPackageInfo(packageName, 0)
            scanPackageInfo(pi, config, force = true, buffer = ApkScanner.newBuffer()) {
                ctx.ensureActive()
            }.first
        }

    /**
     * Scans one [PackageInfo]. Returns the result plus whether it was served from
     * the cache. Failing scans do not throw here — [errorResult] keeps the row in
     * the list with an empty hit set.
     */
    private suspend fun scanPackageInfo(
        pi: PackageInfo,
        config: ScanConfig,
        force: Boolean,
        buffer: ByteArray,
        checkCancelled: () -> Unit,
    ): Pair<AppScanResult, Boolean> {
        checkCancelled()
        val start = SystemClock.elapsedRealtime()
        val ai = pi.applicationInfo ?: throw IllegalArgumentException("no applicationInfo for ${pi.packageName}")

        val versionCode = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else pi.versionCode.toLong()
        val cacheKey = ResultCache.keyFor(pi.packageName, versionCode, pi.lastUpdateTime, config.strategy)

        // Cache hits return before any label resolution — the cached row already
        // carries the label, so warm rescans skip the work entirely.
        if (config.useCache && !force) {
            cache.get(cacheKey)?.let { return it to true }
        }

        val label = try {
            pm.getApplicationLabel(ai).toString().ifEmpty { pi.packageName }
        } catch (e: Exception) {
            pi.packageName
        }

        val apkFiles = ArrayList<Pair<File, String>>(4)
        ai.sourceDir?.let { apkFiles.add(File(it) to "base.apk") }
        ai.splitSourceDirs?.forEach { dir -> apkFiles.add(File(dir) to File(dir).name) }

        val totalBytes = apkFiles.sumOf { it.first.length() }
        var bytesScanned = 0L
        val raw = ArrayList<RawEvidence>()
        for ((file, label) in apkFiles) {
            if (!file.canRead()) continue
            val ok = runCatching {
                // Base-APK detection by path, not file name: some OEM builds install
                // the base under a different name, and DEX_ONLY would skip its dex.
                ApkScanner.scanApk(file, label, config.strategy, isBase = file.path == ai.sourceDir, raw, buffer = buffer) {
                    checkCancelled()
                    false
                }
            }.isSuccess
            if (ok) bytesScanned += file.length()
        }

        val hits = aggregate(raw)
        val confidence = Signatures.confidenceOf(hits, bytesScanned)
        val result = AppScanResult(
            packageName = pi.packageName,
            label = label,
            versionName = pi.versionName,
            versionCode = versionCode,
            isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
            confidence = confidence,
            hits = hits,
            apkPath = ai.sourceDir,
            apkSizeBytes = totalBytes,
            splitCount = ai.splitSourceDirs?.size ?: 0,
            minSdk = ai.minSdkVersion,
            targetSdk = ai.targetSdkVersion,
            firstInstallTime = pi.firstInstallTime,
            lastUpdateTime = pi.lastUpdateTime,
            installer = installerOf(pi.packageName),
            scanMillis = SystemClock.elapsedRealtime() - start,
        )
        if (config.useCache || force) {
            cache.put(cacheKey, result)
        }
        return result to false
    }

    /** Groups raw evidence per signature id, ordered by [Signatures.rank]. */
    private fun aggregate(raw: List<RawEvidence>): List<SignatureHit> {
        if (raw.isEmpty()) return emptyList()

        val stringHits = raw.filterIsInstance<RawHit>()
            .groupBy { it.signatureId }
            .map { (id, hits) ->
                SignatureHit(
                    signatureId = id,
                    total = hits.sumOf { it.count },
                    files = hits.associate { it.fileLabel to it.count },
                )
            }

        val keyEvidence = raw.filterIsInstance<RawKeyHits>()
        val keyHit = if (keyEvidence.isEmpty()) null else {
            val keys = keyEvidence.flatMap { it.keys }.toSet()
            SignatureHit(
                signatureId = ID_COMPOSE_KEYS,
                total = keys.size,
                files = keyEvidence.associate { it.fileLabel to it.keys.size },
                samples = keys.mapNotNull { ComposeKeys.nameOf(it) }.sorted().take(12),
            )
        }

        return (stringHits + listOfNotNull(keyHit)).sortedBy { Signatures.rank(it.signatureId) }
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

    /** A row for an app whose scan threw — keeps its place in the list, no hits. */
    private fun errorResult(pi: PackageInfo, t: Throwable): AppScanResult {
        val ai = pi.applicationInfo
        val label = ai?.let {
            runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() ?: pi.packageName
        } ?: pi.packageName
        return AppScanResult(
            packageName = pi.packageName,
            label = label,
            versionName = pi.versionName,
            versionCode = 0L,
            isSystem = ((ai?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) != 0,
            confidence = Confidence.NONE,
            hits = emptyList(),
            apkPath = ai?.sourceDir,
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
}
