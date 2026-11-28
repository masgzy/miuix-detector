package io.github.masgzy.miuixdetector.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Scan settings, persisted in SharedPreferences and exposed as a [StateFlow]. */
class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(load())
    val config: StateFlow<ScanConfig> = _config.asStateFlow()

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

    private fun load(): ScanConfig = ScanConfig(
        strategy = runCatching {
            ScanStrategy.valueOf(prefs.getString(KEY_STRATEGY, null) ?: ScanStrategy.BALANCED.name)
        }.getOrDefault(ScanStrategy.BALANCED),
        includeSystem = prefs.getBoolean(KEY_INCLUDE_SYSTEM, false),
        useCache = prefs.getBoolean(KEY_USE_CACHE, true),
    )

    private companion object {
        const val KEY_STRATEGY = "strategy"
        const val KEY_INCLUDE_SYSTEM = "includeSystem"
        const val KEY_USE_CACHE = "useCache"
    }
}
