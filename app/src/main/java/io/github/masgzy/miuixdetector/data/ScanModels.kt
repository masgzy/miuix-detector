package io.github.masgzy.miuixdetector.data

import org.json.JSONArray
import org.json.JSONObject

enum class ScanStrategy { DEX_ONLY, BALANCED, FULL }

enum class Confidence { CONFIRMED, SUSPECTED, NONE }

data class ScanConfig(
    val strategy: ScanStrategy = ScanStrategy.BALANCED,
    val includeSystem: Boolean = false,
    val useCache: Boolean = true,
)

data class SignatureHit(
    val signatureId: String,
    val total: Int,
    val files: Map<String, Int>,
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

fun AppScanResult.confidenceRank(): Int = when (confidence) {
    Confidence.CONFIRMED -> 0
    Confidence.SUSPECTED -> 1
    Confidence.NONE -> 2
}

fun AppScanResult.toJson(key: String): JSONObject = JSONObject().apply {
    put("key", key)
    put("pkg", packageName)
    put("label", label)
    put("versionName", versionName ?: "")
    put("versionCode", versionCode)
    put("isSystem", isSystem)
    put("confidence", confidence.name)
    put("apkPath", apkPath ?: "")
    put("apkSize", apkSizeBytes)
    put("splits", splitCount)
    put("minSdk", minSdk)
    put("targetSdk", targetSdk)
    put("firstInstall", firstInstallTime)
    put("lastUpdate", lastUpdateTime)
    put("installer", installer ?: "")
    put("scanMillis", scanMillis)
    put("hits", JSONArray().apply {
        hits.forEach { hit ->
            put(
                JSONObject().apply {
                    put("id", hit.signatureId)
                    put("total", hit.total)
                    put("files", JSONObject(hit.files))
                }
            )
        }
    })
}

fun appScanResultFromJson(o: JSONObject): Pair<String, AppScanResult>? {
    val key = o.optString("key")
    if (key.isEmpty()) return null
    val hits = buildList {
        val arr = o.optJSONArray("hits") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val h = arr.getJSONObject(i)
            val filesObj = h.optJSONObject("files") ?: JSONObject()
            val files = buildMap {
                for (name in filesObj.keys()) {
                    put(name, filesObj.optInt(name, 0))
                }
            }
            add(SignatureHit(h.optString("id"), h.optInt("total", 0), files))
        }
    }
    val result = AppScanResult(
        packageName = o.optString("pkg"),
        label = o.optString("label"),
        versionName = o.optString("versionName").ifEmpty { null },
        versionCode = o.optLong("versionCode"),
        isSystem = o.optBoolean("isSystem"),
        confidence = runCatching { Confidence.valueOf(o.optString("confidence")) }.getOrDefault(Confidence.NONE),
        hits = hits,
        apkPath = o.optString("apkPath").ifEmpty { null },
        apkSizeBytes = o.optLong("apkSize"),
        splitCount = o.optInt("splits"),
        minSdk = o.optInt("minSdk"),
        targetSdk = o.optInt("targetSdk"),
        firstInstallTime = o.optLong("firstInstall"),
        lastUpdateTime = o.optLong("lastUpdate"),
        installer = o.optString("installer").ifEmpty { null },
        scanMillis = o.optLong("scanMillis"),
    )
    return key to result
}
