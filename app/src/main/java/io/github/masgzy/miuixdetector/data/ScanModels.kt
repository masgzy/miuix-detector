package io.github.masgzy.miuixdetector.data

import org.json.JSONArray
import org.json.JSONObject

enum class ScanStrategy { DEX_ONLY, BALANCED, FULL }

enum class Confidence { CONFIRMED, SUSPECTED, NONE }

/** Confidence for display sorting: confirmed first, suspected next, none last. */
val AppScanResult.confidenceRank: Int
    get() = when (confidence) {
        Confidence.CONFIRMED -> 0
        Confidence.SUSPECTED -> 1
        Confidence.NONE -> 2
    }

enum class BadgeSize { SMALL, MEDIUM, LARGE }

data class ScanConfig(
    val strategy: ScanStrategy = ScanStrategy.BALANCED,
    val includeSystem: Boolean = false,
    val useCache: Boolean = true,
)

data class SignatureHit(
    val signatureId: String,
    val total: Int,
    val files: Map<String, Int>,
    /** Up to 12 sample key names for the Compose group-key signature. */
    val samples: List<String> = emptyList(),
)

data class AppScanResult(
    val packageName: String,
    val label: String,
    val versionName: String?,
    val versionCode: Long,
    val isSystem: Boolean,
    val confidence: Confidence,
    val hits: List<SignatureHit>,
    val apkPath: String?,
    val apkSizeBytes: Long,
    val splitCount: Int,
    val minSdk: Int,
    val targetSdk: Int,
    val firstInstallTime: Long,
    val lastUpdateTime: Long,
    val installer: String?,
    val scanMillis: Long,
)

/** Serializes a result together with its cache key. */
fun AppScanResult.toJson(key: String): JSONObject {
    val o = JSONObject()
    o.put("key", key)
    o.put("pkg", packageName)
    o.put("label", label)
    o.put("versionName", versionName ?: "")
    o.put("versionCode", versionCode)
    o.put("isSystem", isSystem)
    o.put("confidence", confidence.name)
    o.put("apkPath", apkPath ?: "")
    o.put("apkSize", apkSizeBytes)
    o.put("splits", splitCount)
    o.put("minSdk", minSdk)
    o.put("targetSdk", targetSdk)
    o.put("firstInstall", firstInstallTime)
    o.put("lastUpdate", lastUpdateTime)
    o.put("installer", installer ?: "")
    o.put("scanMillis", scanMillis)
    val hitsArray = JSONArray()
    hits.forEach { hit ->
        val h = JSONObject()
        h.put("id", hit.signatureId)
        h.put("total", hit.total)
        h.put("files", JSONObject(hit.files))
        if (hit.samples.isNotEmpty()) {
            h.put("samples", JSONArray(hit.samples))
        }
        hitsArray.put(h)
    }
    o.put("hits", hitsArray)
    return o
}

/** Inverse of [toJson]; returns null when the entry has no usable key. */
fun appScanResultFromJson(o: JSONObject): Pair<String, AppScanResult>? {
    val key = o.optString("key")
    if (key.isEmpty()) return null

    val hits = buildList {
        val array = o.optJSONArray("hits") ?: JSONArray()
        for (i in 0 until array.length()) {
            val h = array.getJSONObject(i)
            val files = JSONObject().let { _ ->
                val f = h.optJSONObject("files") ?: JSONObject()
                buildMap {
                    for (name in f.keys()) put(name, f.optInt(name, 0))
                }
            }
            val samples = buildList {
                val s = h.optJSONArray("samples")
                if (s != null) for (i in 0 until s.length()) add(s.optString(i))
            }
            add(SignatureHit(h.optString("id"), h.optInt("total", 0), files, samples))
        }
    }

    val versionName = o.optString("versionName").ifEmpty { null }
    val confidence = runCatching { Confidence.valueOf(o.optString("confidence")) }
        .getOrDefault(Confidence.NONE)
    val apkPath = o.optString("apkPath").ifEmpty { null }
    val installer = o.optString("installer")

    return key to AppScanResult(
        packageName = o.optString("pkg"),
        label = o.optString("label"),
        versionName = versionName,
        versionCode = o.optLong("versionCode"),
        isSystem = o.optBoolean("isSystem"),
        confidence = confidence,
        hits = hits,
        apkPath = apkPath,
        apkSizeBytes = o.optLong("apkSize"),
        splitCount = o.optInt("splits"),
        minSdk = o.optInt("minSdk"),
        targetSdk = o.optInt("targetSdk"),
        firstInstallTime = o.optLong("firstInstall"),
        lastUpdateTime = o.optLong("lastUpdate"),
        installer = installer.ifEmpty { null },
        scanMillis = o.optLong("scanMillis"),
    )
}
