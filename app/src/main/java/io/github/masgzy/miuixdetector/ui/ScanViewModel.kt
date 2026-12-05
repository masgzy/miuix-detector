package io.github.masgzy.miuixdetector.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.masgzy.miuixdetector.data.AppScanResult
import io.github.masgzy.miuixdetector.data.BadgeSize
import io.github.masgzy.miuixdetector.data.Confidence
import io.github.masgzy.miuixdetector.data.ResultCache
import io.github.masgzy.miuixdetector.data.ScanConfig
import io.github.masgzy.miuixdetector.data.ScanStrategy
import io.github.masgzy.miuixdetector.data.SettingsStore
import io.github.masgzy.miuixdetector.data.confidenceRank
import io.github.masgzy.miuixdetector.engine.ScanEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class ScanViewModel(app: Application) : AndroidViewModel(app) {

    enum class Phase { IDLE, SCANNING, DONE, CANCELLED }

    data class UiState(
        val phase: Phase = Phase.IDLE,
        val scanned: Int = 0,
        val total: Int = 0,
        val currentLabel: String = "",
        /** Detected apps only (CONFIRMED + SUSPECTED), sorted for display. */
        val results: List<AppScanResult> = emptyList(),
        /** Apps actually scanned in the last finished scan (cache hits included). */
        val scannedTotal: Int = 0,
        /** How many results were served from the cache this run. */
        val cacheHits: Int = 0,
        /** Size of a picker selection, 0 for a full sweep. */
        val selectedCount: Int = 0,
        /** Config snapshot used by the last scan; null while none ran. */
        val configUsed: ScanConfig? = null,
        val error: String? = null,
    )

    val settingsStore = SettingsStore(app)
    val config: StateFlow<ScanConfig> = settingsStore.config
    val normalizeVersion: StateFlow<Boolean> = settingsStore.normalizeVersion
    val badgeSize: StateFlow<BadgeSize> = settingsStore.badgeSize

    private val cache = ResultCache(app)
    private val engine = ScanEngine(app, cache)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var scanJob: Job? = null

    init {
        // Preload the persisted cache off the main thread, so settings screens and
        // cache-hit scans never read the file on the UI thread.
        viewModelScope.launch(Dispatchers.IO) { cache.warmUp() }
    }

    /** Persists pending cache entries off the main thread; safe even when cancelled. */
    private suspend fun flushCache() =
        withContext(NonCancellable + Dispatchers.IO) { cache.flush().get() }

    /**
     * Starts a full sweep ([selectedPackages] null) or a scan of the selected
     * packages only. Blank and duplicate entries are dropped.
     */
    fun startScan(selectedPackages: Collection<String>? = null) {
        if (_state.value.phase == Phase.SCANNING) return
        val config = settingsStore.config.value
        val selection = selectedPackages
            ?.filter { it.isNotBlank() }
            ?.distinct()
        _state.value = UiState(
            phase = Phase.SCANNING,
            selectedCount = selection?.size ?: 0,
            configUsed = config,
        )
        scanJob = viewModelScope.launch {
            try {
                engine.scanAll(
                    config = config,
                    packageFilter = selection,
                    onProgress = { done, total, lastLabel ->
                        _state.update { it.copy(scanned = done, total = total, currentLabel = lastLabel) }
                    },
                    onResult = { result, fromCache ->
                        if (result.confidence != Confidence.NONE) {
                            _state.update {
                                it.copy(
                                    results = (it.results + result).sortedWith(
                                        compareBy({ r -> r.confidenceRank }, { r -> r.label.lowercase(Locale.ROOT) })
                                    )
                                )
                            }
                        }
                        if (fromCache) {
                            _state.update { it.copy(cacheHits = it.cacheHits + 1) }
                        }
                    },
                )
                _state.update { it.copy(phase = Phase.DONE, scannedTotal = it.scanned) }
                flushCache()
            } catch (e: CancellationException) {
                _state.update { it.copy(phase = Phase.CANCELLED, scannedTotal = it.scanned) }
                flushCache()
            } catch (e: Exception) {
                _state.update {
                    it.copy(phase = Phase.DONE, scannedTotal = it.scanned, error = e.message ?: e.javaClass.simpleName)
                }
                flushCache()
            }
        }
    }

    fun cancelScan() {
        scanJob?.cancel()
    }

    /**
     * Rescans one app outside a full sweep, replacing its row in the results
     * (or dropping it when it came back clean), then reports back via [onDone].
     */
    fun rescanPackage(packageName: String, onDone: (AppScanResult?) -> Unit = {}) {
        viewModelScope.launch {
            val result = runCatching {
                engine.scanPackage(packageName, settingsStore.config.value)
            }.getOrNull()
            if (result != null) {
                _state.update {
                    val updated = if (it.results.any { r -> r.packageName == packageName }) {
                        it.results.map { r -> if (r.packageName == packageName) result else r }
                    } else {
                        it.results + result
                    }
                    it.copy(
                        results = updated
                            .filter { r -> r.confidence != Confidence.NONE }
                            .sortedWith(
                                compareBy({ r -> r.confidenceRank }, { r -> r.label.lowercase(Locale.ROOT) })
                            )
                    )
                }
                flushCache()
            }
            onDone(result)
        }
    }

    fun setStrategy(strategy: ScanStrategy) = settingsStore.setStrategy(strategy)
    fun setIncludeSystem(include: Boolean) = settingsStore.setIncludeSystem(include)
    fun setCacheEnabled(enabled: Boolean) = settingsStore.setCacheEnabled(enabled)
    fun setNormalizeVersion(normalize: Boolean) = settingsStore.setNormalizeVersion(normalize)
    fun setBadgeSize(size: BadgeSize) = settingsStore.setBadgeSize(size)

    /** Clears the persisted cache; call from a coroutine (does file IO). */
    suspend fun clearCache() = withContext(Dispatchers.IO) { cache.clear() }

    val cacheSize: Int
        get() = cache.size
}
