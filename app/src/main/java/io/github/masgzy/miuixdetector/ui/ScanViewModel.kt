package io.github.masgzy.miuixdetector.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.masgzy.miuixdetector.data.AppScanResult
import io.github.masgzy.miuixdetector.data.Confidence
import io.github.masgzy.miuixdetector.data.ResultCache
import io.github.masgzy.miuixdetector.data.ScanConfig
import io.github.masgzy.miuixdetector.data.SettingsStore
import io.github.masgzy.miuixdetector.data.confidenceRank
import io.github.masgzy.miuixdetector.engine.ScanEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ScanViewModel(app: Application) : AndroidViewModel(app) {

    enum class Phase { IDLE, SCANNING, DONE, CANCELLED }

    data class UiState(
        val phase: Phase = Phase.IDLE,
        val scanned: Int = 0,
        val total: Int = 0,
        val currentLabel: String = "",
        /** Detected apps only (CONFIRMED + SUSPECTED), sorted for display. */
        val results: List<AppScanResult> = emptyList(),
        /** Number of apps scanned so far (all of them, including clean ones). */
        val scannedTotal: Int = 0,
        val cacheHits: Int = 0,
        /** Config snapshot taken when the current results were produced. */
        val configUsed: ScanConfig? = null,
        val error: String? = null,
    )

    val settingsStore = SettingsStore(app)
    val config: StateFlow<ScanConfig> = settingsStore.config

    private val cache = ResultCache(app)
    private val engine = ScanEngine(app, cache)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var scanJob: Job? = null

    fun startScan() {
        if (_state.value.phase == Phase.SCANNING) return
        val config = settingsStore.config.value
        _state.value = UiState(phase = Phase.SCANNING, configUsed = config)
        scanJob = viewModelScope.launch {
            try {
                engine.scanAll(
                    config = config,
                    onProgress = { done, total, current ->
                        _state.update { it.copy(scanned = done, total = total, currentLabel = current) }
                    },
                    onResult = { result, fromCache ->
                        if (result.confidence != Confidence.NONE) {
                            _state.update { s ->
                                s.copy(results = (s.results + result).sortedWith(
                                    compareBy({ it.confidenceRank() }, { it.label.lowercase() }),
                                ))
                            }
                        }
                        if (fromCache) {
                            _state.update { it.copy(cacheHits = it.cacheHits + 1) }
                        }
                    },
                )
                _state.update { s ->
                    s.copy(phase = Phase.DONE, scannedTotal = s.scanned)
                }
                cache.flush()
            } catch (e: kotlinx.coroutines.CancellationException) {
                _state.update { it.copy(phase = Phase.CANCELLED, scannedTotal = it.scanned) }
                cache.flush()
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        phase = Phase.DONE,
                        scannedTotal = it.scanned,
                        error = e.message ?: e.javaClass.simpleName,
                    )
                }
                cache.flush()
            }
        }
    }

    fun cancelScan() {
        scanJob?.cancel()
    }

    /** Rescans a single package bypassing the cache; refreshes its entry in [UiState.results]. */
    fun rescanPackage(packageName: String, onDone: (AppScanResult?) -> Unit = {}) {
        viewModelScope.launch {
            val result = runCatching {
                engine.scanPackage(packageName, settingsStore.config.value)
            }.getOrNull()
            if (result != null) {
                _state.update { s ->
                    val merged = if (s.results.any { it.packageName == packageName }) {
                        s.results.map { if (it.packageName == packageName) result else it }
                    } else {
                        s.results + result
                    }
                    s.copy(
                        results = merged
                            .filter { it.confidence != Confidence.NONE }
                            .sortedWith(compareBy({ it.confidenceRank() }, { it.label.lowercase() })),
                    )
                }
                cache.flush()
            }
            onDone(result)
        }
    }

    fun setStrategy(strategy: io.github.masgzy.miuixdetector.data.ScanStrategy) = settingsStore.setStrategy(strategy)

    fun setIncludeSystem(include: Boolean) = settingsStore.setIncludeSystem(include)

    fun setCacheEnabled(enabled: Boolean) = settingsStore.setCacheEnabled(enabled)

    fun clearCache() {
        cache.clear()
    }

    val cacheSize: Int get() = cache.size()
}
