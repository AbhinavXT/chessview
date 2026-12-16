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
import com.abhinavxt.chessview.engine.EngineEval
import com.abhinavxt.chessview.engine.SearchLimits
import com.abhinavxt.chessview.ui.components.EngineLine
import com.abhinavxt.chessview.ui.components.bestLine
import com.abhinavxt.chessview.ui.components.evalText
import kotlinx.coroutines.delay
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
import com.abhinavxt.chessview.data.analysis.analysisNotice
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
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import com.abhinavxt.chessview.chess.Position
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

/** [results] are every result of the player's own side, newest first. */
data class FocusData(val focus: List<com.abhinavxt.chessview.data.database.LessonFocusEntity>, val results: List<com.abhinavxt.chessview.data.database.LessonResultEntity>)

const val BATCH_SIZE = 20

/** What the engine-lines panel shows for the position last requested. */
sealed interface LinesUi {
    data object Off : LinesUi
    /** Nothing requested yet (or cancelled on leaving the review screen). */
    data object Idle : LinesUi
    /**
     * [first] is line 1 from the stored row (if given), shown until the live result arrives. [waitingForAnalysis]:
     * this game's own analysis is running, so the search starts after it ("Lines after analysis finishes").
     */
    data class Loading(val first: EngineLine? = null, val waitingForAnalysis: Boolean = false) : LinesUi
    /** [note] explains an empty list: "Checkmate" or "Stalemate". */
    data class Ready(
        val lines: List<EngineLine>, val depth: Int, val note: String? = null,
        /** Line 1 score, White POV (eval bar, try rating). */
        val cp: Int? = null, val mate: Int? = null,
        /** True while partial depths stream in. */
        val searching: Boolean = false,
    ) : LinesUi
    data class Error(val message: String) : LinesUi
}

// runCatching: android.util.Log is not available in plain unit tests.
private fun engineLog(msg: String) { runCatching { Log.d("EngineLines", msg) } }

const val LINES_DEBOUNCE_MS = 250L
const val LINES_CACHE_SIZE = 300
private val LINES_LIMITS = SearchLimits(depth = 18, maxMillis = 1_500) // main-line positions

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
    private val jobs = java.util.concurrent.ConcurrentHashMap<Long, Job>()

    /** What the ongoing notification shows; null when nothing runs. */
    val notice: Flow<com.abhinavxt.chessview.data.analysis.AnalysisNotice?> by lazy {
        combine(running, batch, ::analysisNotice).distinctUntilChanged()
    }

    /** Cancels the batch and every single-game run (the notification's Cancel); saved rows stay. */
    fun cancelAll() {
        cancelBatch()
        jobs.values.forEach { it.cancel() }
    }

    /** Stops this game's analysis; if it is running as part of a batch, stops the batch. Saved rows stay. */
    fun cancel(gameId: Long) {
        jobs[gameId]?.cancel() ?: cancelBatch()
    }

    /** Starts analysis unless this game is already running. Every failure becomes the error state; none crashes the process. */
    fun start(g: GameEntity, limits: SearchLimits = defaultLimits()) {
        synchronized(this) {
            if (g.id in running.value) return
            running.value += g.id
        }
        errors.value -= g.id
        jobs[g.id] = scope.launch {
            try {
                analyse(g, limits).onFailure { fail(g.id, it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(g.id, e)
            } finally {
                jobs.remove(g.id)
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

const val INSIGHTS_MIN_INTERVAL_MS = 3_000L

/** Emits the first value at once, then at most one (the latest) per [intervalMs]; the last value is never dropped. */
fun <T> Flow<T>.throttled(intervalMs: Long): Flow<T> = conflate().transform { emit(it); delay(intervalMs) }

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
    /** Top-3 engine lines for a FEN, White POV; runs through the shared engine (serialised, off the main thread). */
    private val lines: suspend (String, SearchLimits, ((List<EngineEval>) -> Unit)?) -> List<EngineEval> = { _, _, _ -> emptyList() },
    initialShowLines: Boolean = true,
    private val saveShowLines: (Boolean) -> Unit = {},
    /** The opening book; the first call loads it, so call off the main thread. */
    val openingBook: () -> com.abhinavxt.chessview.data.analysis.OpeningBook? = { null },
    private val lessonDao: com.abhinavxt.chessview.data.database.LessonDao? = null,
    /** Called with the player's name and the import's start time (ms) after an import that added games. */
    private val onImported: (String, Long) -> Unit = { _, _ -> },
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
    private val allGames = active.flatMapLatest { u -> repo.gameSignature(u).distinctUntilChanged().throttled(INSIGHTS_MIN_INTERVAL_MS).map { u to repo.games(u) } } // a long import must not re-query and recompute per batch; the last signature always gets a final refresh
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

    private val _showLines = MutableStateFlow(initialShowLines)
    val showLines: StateFlow<Boolean> = _showLines
    private val _linesState = MutableStateFlow<LinesUi>(if (initialShowLines) LinesUi.Idle else LinesUi.Off)
    val linesState: StateFlow<LinesUi> = _linesState
    @Volatile private var linesJob: Job? = null
    private var linesFen: String? = null
    private var linesSeed: EngineLine? = null
    private var linesGameId: Long? = null
    private val linesCache = object : LinkedHashMap<String, LinesUi.Ready>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LinesUi.Ready>) = size > LINES_CACHE_SIZE
    }

    fun setShowLines(on: Boolean) {
        _showLines.value = on
        saveShowLines(on)
        val fen = linesFen
        if (on && fen != null) requestLines(fen, linesSeed, linesGameId) else if (!on) { linesJob?.cancel(); _linesState.value = LinesUi.Off }
    }

    /**
     * Shows the top 3 lines for [fen]: a newer request cancels the older one (including a running search), a short
     * debounce makes fast stepping free, and results are cached by FEN. The search queues behind the engine's current
     * ply, so a running batch analysis is delayed by at most one ply, never starved. [seed] is line 1 from the stored row.
     */
    fun requestLines(fen: String, seed: EngineLine? = null, gameId: Long? = null, live: Boolean = false) {
        linesJob?.cancel()
        linesFen = fen
        linesSeed = seed
        linesGameId = gameId
        if (!_showLines.value) { _linesState.value = LinesUi.Off; return }
        linesCache[fen]?.let { _linesState.value = it; return }
        // No legal move: nothing to search, and the engine is never called.
        runCatching { Position.fromFen(fen) }.getOrNull()?.takeIf { it.legalMoves().isEmpty() }?.let {
            _linesState.value = LinesUi.Ready(emptyList(), 0, if (it.isCheck()) "Checkmate" else "Stalemate")
            return
        }
        val host = analysisHost
        // Live (side-line) requests do not wait for the game's analysis: they queue on the engine mutex instead.
        val waitFor = if (live) null else gameId
        val blocked = waitFor != null && host != null && waitFor in host.running.value
        _linesState.value = LinesUi.Loading(seed, blocked)
        linesJob = viewModelScope.launch {
            // This game's own analysis owns the engine: wait for it, then search (the re-request).
            if (waitFor != null && host != null) {
                host.running.first { waitFor !in it }
                _linesState.value = LinesUi.Loading(seed)
            }
            delay(LINES_DEBOUNCE_MS)
            runSearch(fen, if (live) SearchLimits.EXPLORE else LINES_LIMITS, stream = live)
        }
    }

    /** Re-searches the position on screen with [SearchLimits.FOCUS], streaming; the result replaces its cache entry. */
    fun deeper() {
        val fen = linesFen ?: return
        if (!_showLines.value) return
        if ((_linesState.value as? LinesUi.Ready)?.note != null) return // checkmate / stalemate: nothing to search
        linesJob?.cancel()
        stateBeforeDeeper = _linesState.value
        (_linesState.value as? LinesUi.Ready)?.let { _linesState.value = it.copy(searching = true) }
            ?: run { _linesState.value = LinesUi.Loading(linesSeed) }
        linesJob = viewModelScope.launch { runSearch(fen, SearchLimits.FOCUS, stream = true) }
    }

    /** Stops a running search and keeps the last partial result on screen. */
    fun stopSearch() {
        linesJob?.cancel()
        val cur = _linesState.value
        _linesState.value = if (cur is LinesUi.Ready) cur.copy(searching = false)
        else if (cur is LinesUi.Loading) stateBeforeDeeper?.takeIf { it !is LinesUi.Loading } ?: LinesUi.Error("Search stopped, try again")
        else cur
    }
    private var stateBeforeDeeper: LinesUi? = null

    /** Final cached line-1 score (cp, mate) for [fen], White POV; null if none. */
    fun scoreOf(fen: String): Pair<Int?, Int?>? = linesCache[fen]?.takeIf { it.cp != null || it.mate != null }?.let { it.cp to it.mate }

    /** First move (UCI) of the final cached line 1 for [fen]; null if none. */
    fun bestOf(fen: String): String? = linesCache[fen]?.lines?.firstOrNull()?.pv?.firstOrNull()

    private fun toReady(fen: String, evals: List<EngineEval>, searching: Boolean): LinesUi.Ready {
        val whiteToMove = fen.split(' ').getOrNull(1) != "b"
        return LinesUi.Ready(
            evals.map { EngineLine(evalText(it.cpWhite, it.mateWhite, true, whiteToMove), bestLine(fen, it.pv.joinToString(" "), 8), it.pv) },
            evals.minOfOrNull { it.depth } ?: 0,
            cp = evals.firstOrNull()?.cpWhite, mate = evals.firstOrNull()?.mateWhite, searching = searching,
        )
    }

    private suspend fun runSearch(fen: String, limits: SearchLimits, stream: Boolean) {
        val job = currentCoroutineContext()[Job]
        // onUpdate runs on the engine thread and must not block: build off main, then check and write together on main.
        val onUpdate: ((List<EngineEval>) -> Unit)? = if (!stream) null else { evals ->
            val ready = toReady(fen, evals, true)
            viewModelScope.launch(Dispatchers.Main.immediate) {
                if (job != null && job.isActive && linesJob === job) _linesState.value = ready
            }
        }
        _linesState.value = try {
            val t0 = System.nanoTime()
            val evals = lines(fen, limits, onUpdate)
            engineLog("${fen.take(24)} ${(System.nanoTime() - t0) / 1_000_000} ms")
            toReady(fen, evals, false).also { linesCache[fen] = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            engineLog("search failed: $e")
            LinesUi.Error("Engine lines unavailable, try again")
        }
    }

    /** The review screen calls this when it leaves (M5.6: from a DisposableEffect): stops any search and goes idle. */
    fun cancelLines() {
        linesJob?.cancel()
        linesFen = null
        linesSeed = null
        linesGameId = null
        _linesState.value = if (_showLines.value) LinesUi.Idle else LinesUi.Off
    }

    private val _importState = MutableStateFlow<ImportUiState>(ImportUiState.Idle)
    val importState: StateFlow<ImportUiState> = _importState

    fun game(url: String): MyGame? = insights.value?.byUrl?.get(url)

    private val pliesCache = HashMap<String, List<Ply>>()

    fun review(url: String): Flow<Review?> {
        val host = analysisHost
        val g = game(url)?.entity
        if (host == null || g == null) return flowOf(null)
        return flow {
            val pgn = repo.pgn(g.id) ?: return@flow emit(null)
            emitAll(combine(host.dao.observePlies(g.id), host.running, host.errors) { rows, run, errs ->
                Review(replayed(pgn), rows, g.id in run, errs[g.id], g.rules == "chess")
            })
        }
    }

    /** The focus lessons and the results of [username]'s own side, for the review's focus card. */
    fun focusData(username: String): Flow<FocusData?> {
        val dao = lessonDao ?: return flowOf(null)
        return combine(dao.observeFocus(username), dao.observeResultsOf(username), ::FocusData)
    }

    private suspend fun replayed(pgn: String): List<Ply> = withContext(Dispatchers.Default) {
        synchronized(pliesCache) { pliesCache[pgn] } ?: (replayOrNull(pgn) ?: emptyList()).also { synchronized(pliesCache) { pliesCache[pgn] = it } }
    }

    /** Runs in the app scope so it carries on when the screen is left; progress shows up as rows in Room. */
    fun analyse(url: String, deep: Boolean? = null) {
        val light = game(url)?.entity ?: return
        val h = analysisHost ?: return
        viewModelScope.launch {
            val g = light.copy(pgn = repo.pgn(light.id) ?: return@launch) // the list rows only carry the headers
            if (deep == null) h.start(g) else h.start(g, if (deep) SearchLimits.DEEP else SearchLimits.REVIEW)
        }
    }

    /** Stops the analysis of this game (the Stop button on the review). */
    fun cancelAnalysis(url: String) {
        val id = game(url)?.entity?.id ?: return
        analysisHost?.cancel(id)
    }

    /** The full PGN of one game, loaded by id. */
    suspend fun pgn(url: String): String? = game(url)?.entity?.id?.let { repo.pgn(it) }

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
            val started = System.currentTimeMillis()
            _importState.value = try {
                val n = repo.importGames(username) { _importState.value = ImportUiState.Running(username, it) }
                onComplete()
                if (n > 0) onImported(username, started)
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
