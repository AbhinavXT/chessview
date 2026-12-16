package com.abhinavxt.chessview.data.puzzles

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

sealed interface TacticsImportState {
    data object Idle : TacticsImportState
    data class Importing(val read: Int, val total: Int) : TacticsImportState
    data object Done : TacticsImportState
    data class Error(val message: String) : TacticsImportState
}

/** Runs [importer] at most once per instance, on [scope], and publishes its progress. */
class TacticsImport(private val importer: LichessImporter, private val scope: CoroutineScope) {
    private val started = AtomicBoolean(false)
    private val _state = MutableStateFlow<TacticsImportState>(TacticsImportState.Idle)
    val state: StateFlow<TacticsImportState> = _state

    fun start() {
        if (!started.compareAndSet(false, true)) return
        _state.value = TacticsImportState.Importing(0, 0)
        scope.launch {
            try {
                importer.import { r, t -> _state.value = TacticsImportState.Importing(r, t) }
                _state.value = TacticsImportState.Done
            } catch (e: CancellationException) {
                started.set(false); _state.value = TacticsImportState.Idle // retryable, not stuck at Importing
                throw e
            } catch (e: Exception) {
                started.set(false) // a later start retries
                _state.value = TacticsImportState.Error(e.message ?: "Import failed")
            }
        }
    }
}
