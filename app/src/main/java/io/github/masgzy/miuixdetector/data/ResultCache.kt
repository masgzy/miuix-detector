package io.github.masgzy.miuixdetector.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * On-disk JSON cache of per-app scan results, keyed by
 * `pkg@versionCode@lastUpdateTime@strategy` — so an entry is reused only while the app
 * has not been updated/reinstalled and the strategy stays the same.
 */
class ResultCache(private val context: Context) {

    private val lock = Any()
    private var loaded = false
    private val entries = LinkedHashMap<String, JSONObject>()
    private var dirty = false
    private var putsSincePersist = 0

    private val file: File
        get() = File(context.filesDir, "scan_cache.json")

    companion object {
        private const val MAX_ENTRIES = 800
        private const val PERSIST_EVERY = 20

        fun keyFor(packageName: String, versionCode: Long, lastUpdateTime: Long, strategy: ScanStrategy): String =
            "$packageName@$versionCode@$lastUpdateTime@${strategy.name}"
    }

    fun get(key: String): AppScanResult? = synchronized(lock) {
        ensureLoaded()
        entries[key]?.let { entry ->
            runCatching { appScanResultFromJson(entry) }.getOrNull()?.second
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
            persist()
        }
    }

    /** Persists pending changes right away (e.g. when a scan finishes). */
    fun flush() = synchronized(lock) {
        ensureLoaded()
        persist()
    }

    fun clear() = synchronized(lock) {
        ensureLoaded()
        entries.clear()
        dirty = true
        persist()
    }

    fun size(): Int = synchronized(lock) {
        ensureLoaded()
        entries.size
    }

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        runCatching {
            if (file.exists()) {
                val root = JSONObject(file.readText())
                val arr = root.optJSONArray("results") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val entry = arr.getJSONObject(i)
                    val key = entry.optString("key")
                    if (key.isNotEmpty()) entries[key] = entry
                }
            }
        }
    }

    private fun persist() {
        if (!dirty) return
        dirty = false
        runCatching {
            val arr = JSONArray()
            entries.values.forEach { arr.put(it) }
            val root = JSONObject().put("version", 1).put("results", arr)
            file.parentFile?.mkdirs()
            file.writeText(root.toString())
        }
    }
}
