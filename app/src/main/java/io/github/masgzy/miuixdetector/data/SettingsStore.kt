package io.github.masgzy.miuixdetector.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Scan and display settings, persisted in SharedPreferences and exposed as [StateFlow]s. */
class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(load())
    val config: StateFlow<ScanConfig> = _config.asStateFlow()

    private val _normalizeVersion = MutableStateFlow(prefs.getBoolean(KEY_NORMALIZE_VERSION, true))
    val normalizeVersion: StateFlow<Boolean> = _normalizeVersion.asStateFlow()

    private val _badgeSize = MutableStateFlow(loadBadgeSize())
    val badgeSize: StateFlow<BadgeSize> = _badgeSize.asStateFlow()

    fun setStrategy(strategy: ScanStrategy) {
        prefs.edit().putString(KEY_STRATEGY, strategy.name).apply()
        _config.value = load()
    }

    fun setIncludeSystem(include: Boolean) {
        prefs.edit().putBoolean(KEY_INCLUDE_SYSTEM, include).apply()
        _config.value = load()
    }

    fun setCacheEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_USE_CACHE, enabled).apply()
        _config.value = load()
    }

    fun setNormalizeVersion(normalize: Boolean) {
        prefs.edit().putBoolean(KEY_NORMALIZE_VERSION, normalize).apply()
        _normalizeVersion.value = normalize
    }

    fun setBadgeSize(size: BadgeSize) {
        prefs.edit().putString(KEY_BADGE_SIZE, size.name).apply()
        _badgeSize.value = size
    }

    private fun load(): ScanConfig = ScanConfig(
        strategy = runCatching {
            ScanStrategy.valueOf(prefs.getString(KEY_STRATEGY, null) ?: "BALANCED")
        }.getOrDefault(ScanStrategy.BALANCED),
        includeSystem = prefs.getBoolean(KEY_INCLUDE_SYSTEM, false),
        useCache = prefs.getBoolean(KEY_USE_CACHE, true),
    )

    private fun loadBadgeSize(): BadgeSize = runCatching {
        BadgeSize.valueOf(prefs.getString(KEY_BADGE_SIZE, null) ?: "MEDIUM")
    }.getOrDefault(BadgeSize.MEDIUM)

    companion object {
        private const val KEY_STRATEGY = "strategy"
        private const val KEY_INCLUDE_SYSTEM = "includeSystem"
        private const val KEY_USE_CACHE = "useCache"
        private const val KEY_NORMALIZE_VERSION = "normalizeVersion"
        private const val KEY_BADGE_SIZE = "badgeSize"
    }
}

/**
 * Renders a version string for display: `null`/empty stays empty, and with
 * [normalize] on, an app-builtin leading `v`/`V` before a digit is stripped so the
 * displayed `v` prefix is added exactly once (no "vv2.30").
 */
fun displayVersion(raw: String?, normalize: Boolean): String {
    if (raw.isNullOrEmpty()) return ""
    if (!normalize) return raw
    var s = raw
    if (s.length >= 2 && (s[0] == 'v' || s[0] == 'V') && s[1].isDigit()) {
        s = s.substring(1)
    }
    return "v$s"
}
