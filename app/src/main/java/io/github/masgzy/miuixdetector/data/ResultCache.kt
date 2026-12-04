package io.github.masgzy.miuixdetector.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * On-disk JSON cache of per-app scan results, keyed by
 * `pkg@versionCode@lastUpdateTime@strategy` — so an entry is reused only while the app
 * has not been updated/reinstalled and the strategy stays the same. Persisted every
 * 20 puts, bounded to 800 entries (oldest evicted first).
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
            persist()
        }
    }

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

    private fun persist() {
        if (!dirty) return
        dirty = false
        runCatching {
            val array = JSONArray()
            entries.values.forEach { array.put(it) }
            val json = JSONObject().put("version", 1).put("results", array)
            file.parentFile?.mkdirs()
            file.writeText(json.toString())
        }
    }
}
