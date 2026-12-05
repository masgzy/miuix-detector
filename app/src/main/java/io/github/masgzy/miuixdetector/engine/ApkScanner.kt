package io.github.masgzy.miuixdetector.engine

import io.github.masgzy.miuixdetector.data.ScanStrategy
import java.io.File
import java.util.concurrent.CancellationException
import java.util.zip.ZipFile

/** A single piece of raw scan evidence, before aggregation. */
sealed interface RawEvidence

/** A string/byte pattern hit: `signatureId` seen `count` times inside `fileLabel`. */
data class RawHit(val signatureId: String, val fileLabel: String, val count: Int) : RawEvidence

/** Distinct Compose group-key literals found inside `fileLabel`. */
data class RawKeyHits(val fileLabel: String, val keys: Set<Int>) : RawEvidence

/**
 * Scans the entries of a single APK (or split) through the shared [PatternAutomaton].
 *
 * Entry *names* are always scanned: the AGSL shader cache files keep their
 * `MiBlendModes…` / `MiuixGlass…` keys in the file name, so the shader signatures
 * surface without reading one byte of content. Entry *content* is selected by
 * [ScanStrategy]: dex only for the base APK, dex + resources.arsc +
 * AndroidManifest.xml for all APKs, or everything — capped at 256 MiB per entry and
 * streamed in 2 MiB chunks, with cancellation checked before every chunk.
 */
object ApkScanner {

    private const val CHUNK_BYTES = 2 shl 20  // 2 MiB: halves read() calls per entry
    private const val MAX_ENTRY_BYTES = 268435456L

    /** Label used for evidence found in entry names rather than entry content. */
    const val ENTRY_NAMES_LABEL = "(entry names)"

    private val DEX_NAME = Regex("classes\\d*\\.dex")

    private val automaton by lazy { PatternAutomaton.build(Signatures.allPatterns) }
    private val patternMeta by lazy { Signatures.allPatterns }

    /**
     * @param apkLabel display label of this APK file ("base.apk" or the split's name)
     * @param isBase true for the base APK — in DEX_ONLY mode only its dex is read
     * @param buffer reusable read buffer; workers pass a shared one to avoid a
     *   fresh 2 MiB allocation per APK
     * @param cancelled polled before every chunk; `true` aborts with [CancellationException]
     */
    fun scanApk(
        apkFile: File,
        apkLabel: String,
        strategy: ScanStrategy,
        isBase: Boolean,
        out: MutableList<RawEvidence>,
        buffer: ByteArray = ByteArray(CHUNK_BYTES),
        cancelled: () -> Boolean = { false },
    ) {
        ZipFile(apkFile).use { zip ->
            // Both sessions are reused across entries (reset before every feed),
            // so an APK with thousands of entries costs no per-entry allocations.
            val nameSession = automaton.session()
            val contentSession = automaton.session()
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                if (cancelled()) throw CancellationException("scan cancelled")
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                val name = entry.name

                // Entry names carry the AGSL shader cache keys — always scanned.
                sessionHitsFor(name.toByteArray(), nameSession)?.let { (counts, keys) ->
                    counts.forEach { (id, count) -> out.add(RawHit(id, ENTRY_NAMES_LABEL, count)) }
                    if (keys.isNotEmpty()) out.add(RawKeyHits(ENTRY_NAMES_LABEL, keys))
                }

                val scanContent = when (strategy) {
                    ScanStrategy.DEX_ONLY -> isBase && DEX_NAME.matches(name)
                    ScanStrategy.BALANCED ->
                        DEX_NAME.matches(name) || name == "resources.arsc" || name == "AndroidManifest.xml"
                    ScanStrategy.FULL -> true
                }
                if (!scanContent || entry.size > MAX_ENTRY_BYTES) continue

                val session = contentSession
                session.reset()
                try {
                    zip.getInputStream(entry).use { stream ->
                        while (true) {
                            if (cancelled()) throw CancellationException("scan cancelled")
                            val n = stream.read(buffer)
                            if (n <= 0) break
                            session.feed(buffer, 0, n)
                        }
                    }
                    collect(if (isBase) name else "$apkLabel!$name", session, out)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Unreadable entry — skip it, the rest of the APK still counts.
                }
            }
        }
    }

    /** A reusable 2 MiB read buffer, so worker threads share one across APKs. */
    fun newBuffer(): ByteArray = ByteArray(CHUNK_BYTES)

    /** Scans a short byte blob (an entry name) and returns its hits, or null if none. */
    private fun sessionHitsFor(
        data: ByteArray,
        session: PatternAutomaton.Session,
    ): Pair<Map<String, Int>, Set<Int>>? {
        if (data.size > 4096) return null
        session.reset()
        session.feed(data, 0, data.size)
        val counts = signatureCounts(session)
        val keys = session.matchedKeys
        if (counts.isEmpty() && keys.isEmpty()) return null
        return counts to keys
    }

    /**
     * Turns a finished session into raw evidence, de-duplicating overlapping
     * signatures: `pkg_slashed` minus descriptor hits, `pkg_dotted` minus nav-key
     * hits, and the raw nav-store key merged into the nav-key total.
     */
    private fun collect(fileLabel: String, session: PatternAutomaton.Session, out: MutableList<RawEvidence>) {
        val counts = signatureCounts(session).toMutableMap()

        val descriptorCount = counts[Signatures.ID_DEX_DESCRIPTOR] ?: 0
        counts[Signatures.ID_PKG_SLASHED]?.let { slashed ->
            val extra = slashed - descriptorCount
            if (extra > 0) counts[Signatures.ID_PKG_SLASHED] = extra
            else counts.remove(Signatures.ID_PKG_SLASHED)
        }
        val navCount = counts[Signatures.ID_NAV_KEYS] ?: 0
        counts[Signatures.ID_PKG_DOTTED]?.let { dotted ->
            val extra = dotted - navCount
            if (extra > 0) counts[Signatures.ID_PKG_DOTTED] = extra
            else counts.remove(Signatures.ID_PKG_DOTTED)
        }
        val rawStores = counts.remove(Signatures.ID_NAV_STORES_RAW) ?: 0
        if (rawStores > 0) {
            counts[Signatures.ID_NAV_KEYS] = navCount + rawStores
        }

        counts.forEach { (id, count) -> out.add(RawHit(id, fileLabel, count)) }
        if (session.matchedKeys.isNotEmpty()) {
            out.add(RawKeyHits(fileLabel, session.matchedKeys.toSet()))
        }
    }

    private fun signatureCounts(session: PatternAutomaton.Session): Map<String, Int> {
        val result = LinkedHashMap<String, Int>()
        val counts = session.patternCounts
        for (i in counts.indices) {
            if (counts[i] > 0) {
                val id = patternMeta[i].signatureId
                result[id] = (result[id] ?: 0) + counts[i]
            }
        }
        return result
    }
}
