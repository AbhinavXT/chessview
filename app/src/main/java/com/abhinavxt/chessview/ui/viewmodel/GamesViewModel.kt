package com.abhinavxt.chessview.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abhinavxt.chessview.data.GameRepository
import com.abhinavxt.chessview.data.NOT_FOUND_MESSAGE
import com.abhinavxt.chessview.data.PlayerException
import com.abhinavxt.chessview.data.PlayerRepository
import com.abhinavxt.chessview.data.RATE_LIMIT_MESSAGE
import com.abhinavxt.chessview.data.chesscom.ChessComHttpException
import com.abhinavxt.chessview.chess.Ply
import com.abhinavxt.chessview.chess.replayOrNull
import com.abhinavxt.chessview.data.ImportProgress
import com.abhinavxt.chessview.data.database.AnalysisDao
import com.abhinavxt.chessview.engine.SearchLimits
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.insights.GameFilter
import com.abhinavxt.chessview.data.insights.Insights
import com.abhinavxt.chessview.data.insights.MyGame
import com.abhinavxt.chessview.data.insights.computeInsights
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.cancelAndJoin
import com.abhinavxt.chessview.data.normalise
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface ImportUiState {
    data object Idle : ImportUiState
    data class Running(val username: String, val progress: ImportProgress?) : ImportUiState
    data class Done(val newGames: Int) : ImportUiState
    data class Failed(val message: String) : ImportUiState
}

/** Everything the review screen needs for one game; [plies] is empty when the game cannot be replayed. */
data class Review(
    val plies: List<Ply>,
    val analysis: List<PlyAnalysisEntity>,
    val running: Boolean,
    val error: String?,
    val standardRules: Boolean,
)

const val BATCH_SIZE = 20

/** [currentGameId] is null between games and once [finished]; cancelling clears the whole state to null. */
data class BatchProgress(val done: Int, val total: Int, val currentGameId: Long?, val finished: Boolean = false)

/**
 * App-scoped owner of background analysis: the running set and errors live here, so a recreated Activity sees a job
 * that is already running and cannot start a duplicate.
 */
class AnalysisHost(
    val dao: AnalysisDao,
    private val analyse: suspend (GameEntity, SearchLimits) -> Result<Unit>,
    private val scope: CoroutineScope,
    private val defaultLimits: () -> SearchLimits = { SearchLimits.REVIEW },
) {
    val running = MutableStateFlow<Set<Long>>(emptySet())
    val errors = MutableStateFlow<Map<Long, String>>(emptyMap())

    /** Starts analysis unless this game is already running. Every failure becomes the error state; none crashes the process. */
    fun start(g: GameEntity, limits: SearchLimits = defaultLimits()) {
        synchronized(this) {
            if (g.id in running.value) return
            running.value += g.id
        }
        errors.value -= g.id
        scope.launch {
            try {
                analyse(g, limits).onFailure { fail(g.id, it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(g.id, e)
            } finally {
                running.value -= g.id
            }
        }
    }

    private val _batch = MutableStateFlow<BatchProgress?>(null)
    val batch: StateFlow<BatchProgress?> = _batch
    private var batchJob: Job? = null

    /** Analyses [games] one after another; no-op while a batch runs. Games already completed or running are skipped. */
    fun startBatch(games: List<GameEntity>) {
        synchronized(this) {
            if (batchJob?.isActive == true) return
            _batch.value = BatchProgress(0, games.size, null)
            val limits = defaultLimits()
            val job = scope.launch(start = CoroutineStart.LAZY) { runBatch(games, limits) }
            batchJob = job
            job.start()
        }
    }

    /** Stops the current game (saved rows stay) and clears progress. */
    fun cancelBatch() {
        synchronized(this) {
            batchJob?.cancel()
            batchJob = null
            _batch.value = null
        }
    }

    private suspend fun runBatch(games: List<GameEntity>, limits: SearchLimits) {
        val job = currentCoroutineContext()[Job]!!
        // Writes are dropped once cancelBatch has run, so a cancelled batch can never repopulate the state.
        fun publish(p: BatchProgress?) = synchronized(this) { if (batchJob === job && job.isActive) _batch.value = p }
        try {
            games.forEachIndexed { i, g ->
                currentCoroutineContext().ensureActive()
                if (g.id !in dao.completedGameIds()) {
                    publish(BatchProgress(i, games.size, g.id))
                    runOne(g, limits)
                }
            }
            publish(BatchProgress(games.size, games.size, null, finished = true))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            games.firstOrNull()?.let { fail(it.id, e) }
            publish(null)
        }
    }

    private suspend fun runOne(g: GameEntity, limits: SearchLimits) {
        synchronized(this) {
            if (g.id in running.value) return
            running.value += g.id
        }
        errors.value -= g.id
        try {
            analyse(g, limits).onFailure { fail(g.id, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fail(g.id, e)
        } finally {
            running.value -= g.id
        }
    }

    private fun fail(id: Long, e: Throwable) {
        errors.value += id to (e.message ?: "Analysis failed")
    }
}

const val ADD_TIMEOUT_MS = 20_000L

sealed interface AddState {
    data object Idle : AddState
    data object Busy : AddState
    data class Error(val message: String) : AddState
    data object Done : AddState
}

const val FAILURE_MESSAGE = "Couldn't reach chess.com. Check your connection and try again."

fun importErrorMessage(e: IOException): String = when ((e as? ChessComHttpException)?.code) {
    404, 410 -> NOT_FOUND_MESSAGE
    429 -> RATE_LIMIT_MESSAGE
    else -> FAILURE_MESSAGE
}

@OptIn(ExperimentalCoroutinesApi::class)
class GamesViewModel(
    private val repo: GameRepository,
    private val players: PlayerRepository,
    private val analysisHost: AnalysisHost? = null,
    compute: CoroutineDispatcher = Dispatchers.Default,
    private val onError: (Throwable) -> Unit = { Log.w("GamesViewModel", "Import failed", it) },
) : ViewModel() {
    private val active = players.active
    val activePlayer: StateFlow<String> = active
    val owner: String = players.owner

    /** Owner first. */
    val playerList: StateFlow<List<String>> =
        players.players().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), listOf(players.owner))

    fun selectPlayer(username: String) { viewModelScope.launch { players.select(username) } }

    private val _addState = MutableStateFlow<AddState>(AddState.Idle)
    val addState: StateFlow<AddState> = _addState

    /** Forgets a finished or failed add (the dialog was opened or closed); a running add is left alone. */
    fun resetAdd() { if (_addState.value !is AddState.Busy) _addState.value = AddState.Idle }

    /**
     * Adds, selects and starts importing the player, in the ViewModel scope so closing the dialog or rotating does not
     * cancel it. Blank input and a second call while busy are ignored.
     */
    fun addPlayer(raw: String) {
        if (raw.isBlank() || _addState.value is AddState.Busy) return
        _addState.value = AddState.Busy
        viewModelScope.launch {
            try {
                val u = withTimeout(ADD_TIMEOUT_MS) { players.add(raw) }
                withContext(NonCancellable) { players.select(u) } // the row exists now, so it must also become active
                import()
                _addState.value = AddState.Done
            } catch (e: PlayerException) {
                _addState.value = AddState.Error(e.message ?: FAILURE_MESSAGE)
            } catch (e: TimeoutCancellationException) {
                _addState.value = AddState.Error(FAILURE_MESSAGE)
            }
        }
    }

    /** Games paired with the player they were loaded for, so games and username are never out of step. */
    private val allGames = active.flatMapLatest { u -> repo.games(u).map { u to it } }
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 1)

    val games: StateFlow<List<GameEntity>> =
        allGames.map { it.second }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** null while computing: show a spinner, not an empty state. */
    val insights: StateFlow<Insights?> = allGames
        .mapLatest { (u, g) -> computeInsights(g, u) }
        .flowOn(compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _filter = MutableStateFlow(GameFilter())
    val filter: StateFlow<GameFilter> = _filter
    fun setFilter(f: GameFilter) { _filter.value = f }

    val filteredGames: StateFlow<List<MyGame>?> =
        combine(insights.filterNotNull(), _filter) { i, f -> i.games.filter(f::matches) }
            .flowOn(compute)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // Switching player resets the filter and stops an import of the previous player (saved months stay saved).
        viewModelScope.launch {
            active.drop(1).collect {
                _filter.value = GameFilter()
                synchronized(pliesCache) { pliesCache.clear() }
                if (importUser != it) cancelImport() // an import already started for the new player (select then import) stays
            }
        }
    }

    private val _importState = MutableStateFlow<ImportUiState>(ImportUiState.Idle)
    val importState: StateFlow<ImportUiState> = _importState

    fun game(url: String): MyGame? = insights.value?.byUrl?.get(url)

    private val pliesCache = HashMap<String, List<Ply>>()

    fun review(url: String): Flow<Review?> {
        val host = analysisHost
        val g = game(url)?.entity
        if (host == null || g == null) return flowOf(null)
        return combine(host.dao.observePlies(g.id), host.running, host.errors) { rows, run, errs ->
            Review(replayed(g.pgn), rows, g.id in run, errs[g.id], g.rules == "chess")
        }
    }

    private suspend fun replayed(pgn: String): List<Ply> = withContext(Dispatchers.Default) {
        synchronized(pliesCache) { pliesCache[pgn] } ?: (replayOrNull(pgn) ?: emptyList()).also { synchronized(pliesCache) { pliesCache[pgn] = it } }
    }

    /** Runs in the app scope so it carries on when the screen is left; progress shows up as rows in Room. */
    fun analyse(url: String, deep: Boolean? = null) {
        val g = game(url)?.entity ?: return
        val h = analysisHost ?: return
        if (deep == null) h.start(g) else h.start(g, if (deep) SearchLimits.DEEP else SearchLimits.REVIEW)
    }

    private var quietImport = false
    private var importJob: Job? = null
    private var importUser: String? = null

    /** Stops a running import; months already saved stay saved. */
    fun cancelImport() {
        importJob?.cancel()
        importJob = null
        if (_importState.value is ImportUiState.Running) _importState.value = ImportUiState.Idle
    }

    /** Stops the player's import and waits for it, so nothing is saved after the rows are deleted, then removes the player. */
    suspend fun removePlayer(username: String) {
        if (importUser == normalise(username)) {
            importJob?.cancelAndJoin()
            cancelImport()
        }
        players.remove(username)
    }

    /** Fire-and-forget [removePlayer] that survives the dialog closing or a rotation. */
    fun requestRemove(username: String) { viewModelScope.launch { removePlayer(username) } }

    /**
     * quiet: a failure or zero new games ends Idle instead of showing a message. A non-quiet call during a
     * running quiet import upgrades it. onComplete runs on success or IOException, not on cancellation.
     */
    fun import(quiet: Boolean = false, onComplete: () -> Unit = {}) {
        val username = active.value
        val running = _importState.value as? ImportUiState.Running
        if (running != null) {
            if (running.username == username) {
                if (!quiet) quietImport = false
                return
            }
            cancelImport() // the running import belongs to another player
        }
        quietImport = quiet
        _importState.value = ImportUiState.Running(username, null)
        importUser = username
        importJob = viewModelScope.launch {
            _importState.value = try {
                val n = repo.importGames(username) { _importState.value = ImportUiState.Running(username, it) }
                onComplete()
                if (quietImport && n == 0) ImportUiState.Idle else ImportUiState.Done(n)
            } catch (e: IOException) {
                onError(e)
                onComplete()
                if (quietImport) ImportUiState.Idle else ImportUiState.Failed(importErrorMessage(e))
            }
        }
    }

    /** Called once the Done/Failed message has been shown. */
    fun messageShown() {
        if (_importState.value !is ImportUiState.Running) _importState.value = ImportUiState.Idle
    }
}
