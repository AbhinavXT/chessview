package com.abhinavxt.chessview.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abhinavxt.chessview.data.GameRepository
import com.abhinavxt.chessview.data.ImportProgress
import com.abhinavxt.chessview.data.database.GameEntity
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ImportUiState {
    data object Idle : ImportUiState
    data class Running(val progress: ImportProgress?) : ImportUiState
    data class Done(val newGames: Int) : ImportUiState
    data class Failed(val message: String) : ImportUiState
}

const val FAILURE_MESSAGE = "Couldn't reach chess.com. Check your connection and try again."

class GamesViewModel(
    private val repo: GameRepository,
    private val username: String,
    private val onError: (Throwable) -> Unit = { Log.w("GamesViewModel", "Import failed", it) },
) : ViewModel() {
    val games: StateFlow<List<GameEntity>> =
        repo.games().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _importState = MutableStateFlow<ImportUiState>(ImportUiState.Idle)
    val importState: StateFlow<ImportUiState> = _importState

    fun import() {
        if (_importState.value is ImportUiState.Running) return
        _importState.value = ImportUiState.Running(null)
        viewModelScope.launch {
            _importState.value = try {
                ImportUiState.Done(repo.importGames(username) { _importState.value = ImportUiState.Running(it) })
            } catch (e: IOException) {
                onError(e)
                ImportUiState.Failed(FAILURE_MESSAGE)
            }
        }
    }

    /** Called once the Done/Failed message has been shown. */
    fun messageShown() {
        if (_importState.value !is ImportUiState.Running) _importState.value = ImportUiState.Idle
    }
}
