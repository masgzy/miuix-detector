package io.github.masgzy.miuixdetector.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.Future

/**
 * On-disk JSON cache of per-app scan results, keyed by
 * `pkg@versionCode@lastUpdateTime@strategy` — so an entry is reused only while the app
 * has not been updated/reinstalled and the strategy stays the same. Persisted
 * asynchronously every 20 puts on a single background thread, bounded to 800 entries
 * (oldest evicted first).
 *
 * All disk writes happen on the persist executor — never on the calling thread — and
 * writes are atomic (temp file + rename), so a process death mid-write cannot leave a
 * truncated cache behind. [warmUp] preloads the file off the main thread; every later
 * read is memory-only.
 */
class ResultCache(private val context: Context) {

    private val lock = Any()
    private var loaded = false
    private val entries = LinkedHashMap<String, JSONObject>()
    private var dirty = false
    private var putsSincePersist = 0
    private val persistExecutor =
        Executors.newSingleThreadExecutor { r -> Thread(r, "result-cache-persist").apply { isDaemon = true } }

    private val file: File
        get() = File(context.filesDir, "scan_cache.json")

    companion object {
        private const val MAX_ENTRIES = 800
        private const val PERSIST_EVERY = 20

        fun keyFor(packageName: String, versionCode: Long, lastUpdateTime: Long, strategy: ScanStrategy): String =
            "$packageName@$versionCode@$lastUpdateTime@${strategy.name}"
    }

    operator fun get(key: String): AppScanResult? = synchronized(lock) {
        ensureLoaded()
        entries[key]?.let { json ->
            appScanResultFromJson(json)?.second
        }
    }

    fun put(key: String, result: AppScanResult) = synchronized(lock) {
        ensureLoaded()
        entries[key] = result.toJson(key)
        dirty = true
        while (entries.size > MAX_ENTRIES) {
            entries.remove(entries.keys.first())
        }
        if (++putsSincePersist >= PERSIST_EVERY) {
            putsSincePersist = 0
            schedulePersist()
        }
    }

    /** Waits for every pending write to reach the disk. Call from a worker dispatcher. */
    fun flush(): Future<*> = synchronized(lock) {
        ensureLoaded()
        val snapshot = snapshotForPersist()
        persistExecutor.submit { writeToDisk(snapshot) }
    }

    fun clear() {
        val snapshot = synchronized(lock) {
            ensureLoaded()
            entries.clear()
            snapshotForPersist()
        }
        // Snapshot is empty after a clear — force the write so stale entries on
        // disk are actually erased (and do not resurrect on the next launch).
        persistExecutor.execute { writeToDisk(snapshot, force = true) }
    }

    /** Preloads the cache file (call once on a background dispatcher at startup). */
    fun warmUp() = synchronized(lock) { ensureLoaded() }

    val size: Int
        get() = synchronized(lock) {
            ensureLoaded()
            entries.size
        }

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        runCatching {
            if (file.exists()) {
                val array = JSONObject(file.readText()).optJSONArray("results") ?: JSONArray()
                for (i in 0 until array.length()) {
                    val o = array.getJSONObject(i)
                    val key = o.optString("key")
                    if (key.isNotEmpty()) entries[key] = o
                }
            }
        }
    }

    /** Takes a writable snapshot and clears the dirty flag. Caller holds [lock]. */
    private fun snapshotForPersist(): List<JSONObject> {
        if (!dirty) return emptyList()
        dirty = false
        return entries.values.toList()
    }

    private fun schedulePersist() {
        val snapshot = snapshotForPersist()
        if (snapshot.isNotEmpty()) {
            persistExecutor.execute { writeToDisk(snapshot) }
        }
    }

    /** Atomic write: temp file first, then rename over the real cache. */
    private fun writeToDisk(snapshot: List<JSONObject>, force: Boolean = false) {
        if (snapshot.isEmpty() && !force) return
        runCatching {
            val array = JSONArray()
            snapshot.forEach { array.put(it) }
            val json = JSONObject().put("version", 1).put("results", array)
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(json.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(json.toString())
                tmp.delete()
            }
        }
    }
}
