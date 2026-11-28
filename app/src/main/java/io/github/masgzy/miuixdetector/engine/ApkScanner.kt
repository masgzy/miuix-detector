package io.github.masgzy.miuixdetector.engine

import io.github.masgzy.miuixdetector.data.ScanStrategy
import java.io.File
import java.util.zip.ZipFile

/** One raw byte-pattern hit inside a single APK entry. */
class RawHit(val signatureId: String, val fileLabel: String, val count: Int)

/**
 * Byte-level APK scanner. Reads ZIP entries according to the scan strategy and counts
 * miuix signature patterns in their raw bytes.
 *
 * Strategies:
 *  - [ScanStrategy.DEX_ONLY]  : `classes*.dex` of the base APK only (fastest).
 *  - [ScanStrategy.BALANCED]  : dex + `resources.arsc` + `AndroidManifest.xml` of the
 *                               base APK and all installed splits (default).
 *  - [ScanStrategy.FULL]      : every entry of the base APK and all splits (assets,
 *                               native libs, entry names, ...).
 */
object ApkScanner {

    private const val MAX_ENTRY_BYTES = 32L * 1024 * 1024

    private val P_DESCRIPTOR = "Ltop/yukonga/miuix/kmp/".toByteArray()
    private val P_SLASHED = "top/yukonga/miuix/kmp".toByteArray()
    private val P_DOTTED = "top.yukonga.miuix.kmp".toByteArray()
    private val P_NAV = "top.yukonga.miuix.kmp.nav.".toByteArray()
    private val P_NAV_STORES = "miuix-nav-entry-stores:".toByteArray()
    private val P_BLEND = "MiBlendModes".toByteArray()
    private val P_GLASS = "MiuixGlass".toByteArray()
    private val P_EDGE = "MiuixEdgeStroke".toByteArray()
    private val P_URL = "github.com/compose-miuix-ui/miuix".toByteArray()
    private val P_IU = "iuix".toByteArray()
    private val P_KONG = "ukong".toByteArray()

    private val DEX_NAME = Regex("classes\\d*\\.dex")

    /** Counts non-overlapping occurrences of [pattern] in [data] (stops at [limit]). */
    fun count(data: ByteArray, pattern: ByteArray, limit: Int = 100_000): Int {
        if (pattern.isEmpty() || data.size < pattern.size) return 0
        val first = pattern[0]
        val end = data.size - pattern.size
        var count = 0
        var i = 0
        outer@ while (i <= end) {
            if (data[i] == first) {
                for (j in 1 until pattern.size) {
                    if (data[i + j] != pattern[j]) {
                        i++
                        continue@outer
                    }
                }
                count++
                if (count >= limit) return count
                i += pattern.size
            } else {
                i++
            }
        }
        return count
    }

    /** Scans one entry's bytes and emits the signature hits it produces. */
    fun scanFile(fileLabel: String, data: ByteArray): List<RawHit> {
        val hits = mutableListOf<RawHit>()

        val descriptor = count(data, P_DESCRIPTOR)
        val slashed = count(data, P_SLASHED)
        val dotted = count(data, P_DOTTED)
        val nav = count(data, P_NAV)
        val navStores = count(data, P_NAV_STORES)
        val blend = count(data, P_BLEND)
        val glass = count(data, P_GLASS)
        val edge = count(data, P_EDGE)
        val url = count(data, P_URL)
        val iu = count(data, P_IU)
        val kong = count(data, P_KONG)

        if (descriptor > 0) hits += RawHit(Signatures.ID_DEX_DESCRIPTOR, fileLabel, descriptor)
        (slashed - descriptor).takeIf { it > 0 }?.let {
            hits += RawHit(Signatures.ID_PKG_SLASHED, fileLabel, it)
        }
        (dotted - nav).takeIf { it > 0 }?.let {
            hits += RawHit(Signatures.ID_PKG_DOTTED, fileLabel, it)
        }
        if (nav > 0) hits += RawHit(Signatures.ID_NAV_KEYS, fileLabel, nav)
        if (navStores > 0) hits += RawHit(Signatures.ID_NAV_KEYS, fileLabel, navStores)
        if (blend > 0) hits += RawHit(Signatures.ID_BLEND_SHADER, fileLabel, blend)
        if (glass > 0) hits += RawHit(Signatures.ID_GLASS_SHADER, fileLabel, glass)
        if (edge > 0) hits += RawHit(Signatures.ID_EDGE_STROKE, fileLabel, edge)
        if (url > 0) hits += RawHit(Signatures.ID_REPO_URL, fileLabel, url)
        // Generic tier (case-tolerant fragments; subsumes Miuix/MIUIX variants).
        if (iu > 0) hits += RawHit(Signatures.ID_GENERIC, fileLabel, iu)
        if (kong > 0) hits += RawHit(Signatures.ID_GENERIC, fileLabel, kong)

        return hits
    }

    /**
     * Scans one APK file (base or split) into [out].
     *
     * @param apkFile the APK on disk (e.g. `/data/app/.../base.apk`).
     * @param apkLabel short display label, used as a prefix for split entry names.
     * @param isBase true when this is the base APK rather than an installed split.
     */
    fun scanApk(apkFile: File, apkLabel: String, strategy: ScanStrategy, isBase: Boolean, out: MutableList<RawHit>) {
        ZipFile(apkFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                val name = entry.name
                val scanThis = when (strategy) {
                    ScanStrategy.DEX_ONLY -> isBase && DEX_NAME.matches(name)
                    ScanStrategy.BALANCED ->
                        DEX_NAME.matches(name) || name == "resources.arsc" || name == "AndroidManifest.xml"
                    ScanStrategy.FULL -> true
                }
                if (!scanThis) continue
                if (entry.size > MAX_ENTRY_BYTES) continue
                val data = try {
                    zip.getInputStream(entry).readBytes()
                } catch (_: Exception) {
                    continue
                }
                val label = if (isBase) name else "$apkLabel!$name"
                out += scanFile(label, data)
            }
        }
    }
}
