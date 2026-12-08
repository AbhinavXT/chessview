package com.abhinavxt.chessview.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abhinavxt.chessview.data.GameRepository
import com.abhinavxt.chessview.data.ImportProgress
import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.insights.GameFilter
import com.abhinavxt.chessview.data.insights.Insights
import com.abhinavxt.chessview.data.insights.MyGame
import com.abhinavxt.chessview.data.insights.computeInsights
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ImportUiState {
    data object Idle : ImportUiState
    data class Running(val progress: ImportProgress?) : ImportUiState
    data class Done(val newGames: Int) : ImportUiState
    data class Failed(val message: String) : ImportUiState
}

const val FAILURE_MESSAGE = "Couldn't reach chess.com. Check your connection and try again."

@OptIn(ExperimentalCoroutinesApi::class)
class GamesViewModel(
    private val repo: GameRepository,
    private val username: String,
    compute: CoroutineDispatcher = Dispatchers.Default,
    private val onError: (Throwable) -> Unit = { Log.w("GamesViewModel", "Import failed", it) },
) : ViewModel() {
    val games: StateFlow<List<GameEntity>> =
        repo.games().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** null while computing: show a spinner, not an empty state. */
    val insights: StateFlow<Insights?> = repo.games()
        .mapLatest { computeInsights(it, username) }
        .flowOn(compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _filter = MutableStateFlow(GameFilter())
    val filter: StateFlow<GameFilter> = _filter
    fun setFilter(f: GameFilter) { _filter.value = f }

    val filteredGames: StateFlow<List<MyGame>?> =
        combine(insights.filterNotNull(), _filter) { i, f -> i.games.filter(f::matches) }
            .flowOn(compute)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _importState = MutableStateFlow<ImportUiState>(ImportUiState.Idle)
    val importState: StateFlow<ImportUiState> = _importState

    fun game(url: String): MyGame? = insights.value?.byUrl?.get(url)

    /** quiet: a failure or zero new games ends Idle instead of showing a message. */
    fun import(quiet: Boolean = false) {
        if (_importState.value is ImportUiState.Running) return
        _importState.value = ImportUiState.Running(null)
        viewModelScope.launch {
            _importState.value = try {
                val n = repo.importGames(username) { _importState.value = ImportUiState.Running(it) }
                if (quiet && n == 0) ImportUiState.Idle else ImportUiState.Done(n)
            } catch (e: IOException) {
                onError(e)
                if (quiet) ImportUiState.Idle else ImportUiState.Failed(FAILURE_MESSAGE)
            }
        }
    }

    /** Called once the Done/Failed message has been shown. */
    fun messageShown() {
        if (_importState.value !is ImportUiState.Running) _importState.value = ImportUiState.Idle
    }
}
