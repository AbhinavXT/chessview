package com.abhinavxt.chessview.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abhinavxt.chessview.chess.START_FEN
import com.abhinavxt.chessview.chess.replay
import com.abhinavxt.chessview.data.GameRepository
import com.abhinavxt.chessview.data.insights.DrillJudgement
import com.abhinavxt.chessview.data.insights.drillOver
import com.abhinavxt.chessview.data.insights.judgeMove
import com.abhinavxt.chessview.data.insights.pickReply
import com.abhinavxt.chessview.data.insights.usualMove
import com.abhinavxt.chessview.data.insights.weakScorePercent
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random
import com.abhinavxt.chessview.data.insights.OpeningTree
import com.abhinavxt.chessview.data.insights.Side
import com.abhinavxt.chessview.data.insights.outcomeOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

private const val PAGE = 500

@OptIn(ExperimentalCoroutinesApi::class)
class OpeningExplorerViewModel(
    private val repo: GameRepository,
    activePlayer: StateFlow<String>,
    private val compute: CoroutineDispatcher = Dispatchers.Default,
    private val random: Random = Random.Default,
    private val replyDelayMs: Long = 400,
) : ViewModel() {
    private val _side = MutableStateFlow(Side.White)
    val side: StateFlow<Side> = _side
    private val _path = MutableStateFlow(emptyList<String>())
    /** SAN moves played from the start position. */
    val path: StateFlow<List<String>> = _path

    fun setSide(s: Side) { _side.value = s }
    fun play(san: String) { _path.value = _path.value + san }
    fun up() { _path.value = _path.value.dropLast(1) }
    fun reset() { _path.value = emptyList() }

    /** Drill state lives here so it survives rotation. [good] true = green. */
    data class Feedback(val text: String, val good: Boolean, val hint: String? = null)
    data class Drill(
        val start: List<String>,
        val path: List<String>,
        val answered: Int = 0,
        val correct: Int = 0,
        val triedHere: Boolean = false,
        val feedback: Feedback? = null,
        val over: Boolean = false,
    ) {
        val fen: String by lazy(LazyThreadSafetyMode.NONE) { if (path.isEmpty()) START_FEN else replay(START_FEN, path).last().fenAfter }
    }

    private val _drill = MutableStateFlow<Drill?>(null)
    val drill: StateFlow<Drill?> = _drill
    private var drillJob: Job? = null
    private var watchJob: Job? = null

    private fun isPlayerTurn(d: Drill) = (d.path.size % 2 == 0) == (side.value == Side.White)

    fun startDrill() = beginDrill(_path.value)

    fun restartDrill() { _drill.value?.let { beginDrill(it.start) } }

    private fun beginDrill(from: List<String>) {
        _drill.value = Drill(from, from)
        // A rebuilt tree (new games) may no longer contain the position: end the drill rather than strand the player.
        watchJob?.cancel()
        watchJob = viewModelScope.launch {
            tree.collect { t -> _drill.value?.let { if (!it.over && t != null && drillOver(t, it.path)) _drill.value = it.copy(over = true) } }
        }
        advance()
    }

    /** Leaves the drill; [toStart] puts the explorer back at the drill's starting position. */
    fun exitDrill(toStart: Boolean = false) {
        drillJob?.cancel(); watchJob?.cancel()
        if (toStart) _drill.value?.let { d -> _path.value = tree.value?.existingPrefix(d.start) ?: d.start }
        _drill.value = null
    }

    /** Plays opponent replies until it is the player's turn or the drill is over. */
    private fun advance() {
        drillJob?.cancel()
        drillJob = viewModelScope.launch {
            while (true) {
                val d = _drill.value ?: return@launch
                val t = tree.value
                if (t == null || drillOver(t, d.path)) { _drill.value = d.copy(over = true); return@launch }
                if (isPlayerTurn(d)) { _drill.value = d.copy(triedHere = false); return@launch }
                delay(replyDelayMs)
                val san = pickReply(t.children(d.path), random) ?: run { _drill.value = d.copy(over = true); return@launch }
                _drill.value = d.copy(path = d.path + san)
            }
        }
    }

    /** The drill and tree when the player may move now; ends the drill if the position left the tree. */
    private fun playerTurn(): Pair<Drill, OpeningTree>? {
        val d = _drill.value ?: return null
        val t = tree.value ?: return null
        if (d.over || !isPlayerTurn(d)) return null
        if (drillOver(t, d.path)) { _drill.value = d.copy(over = true); return null }
        return d to t
    }

    /** The player moved [uci] on the drill board. */
    fun drillMove(uci: String) {
        val (d, t) = playerTurn() ?: return
        val kids = t.children(d.path)
        when (val j = judgeMove(d.fen, kids, uci)) {
            DrillJudgement.Usual -> playUsual(d, kids.first().first, "Your usual move", good = true)
            is DrillJudgement.Other -> retry(d, Feedback("You usually play ${j.usualSan} (${j.usualGames} of ${j.totalGames} games)", false))
            DrillJudgement.Unseen -> retry(d, Feedback("You have not played this here", false))
        }
    }

    private fun retry(d: Drill, f: Feedback) {
        _drill.value = d.copy(answered = d.answered + if (d.triedHere) 0 else 1, triedHere = true, feedback = f)
    }

    /** Plays the usual move for the player. */
    fun drillShow() {
        val (d, t) = playerTurn() ?: return
        val san = usualMove(t.children(d.path)) ?: return
        playUsual(d, san, "Shown: your usual move was $san", good = false)
    }

    private fun playUsual(d: Drill, san: String, text: String, good: Boolean) {
        val first = !d.triedHere // the first answer at a position decides whether it counts
        val weak = tree.value?.node(d.path + san)?.let { weakScorePercent(it.wdl) }
        _drill.value = d.copy(
            path = d.path + san,
            answered = d.answered + if (first) 1 else 0,
            correct = d.correct + if (good && first) 1 else 0,
            triedHere = false,
            feedback = Feedback(text, good, weak?.let { "This line scores $it% for you" }),
        )
        advance()
    }

    private var shown: Pair<String, Side>? = null
    private val cache = HashMap<Triple<String, Side, String>, OpeningTree>() // keyed by the games' change signature so an import invalidates it

    /** null while building. */
    val tree: StateFlow<OpeningTree?> =
        activePlayer.flatMapLatest { u -> combine(_side, repo.gameSignature(u).distinctUntilChanged()) { s, n -> Triple(u, s, n) } }.flatMapLatest { (u, s, n) ->
            flow {
                val key = Triple(u, s, n)
                if (u to s != shown) { // another player or side: start over; a count change keeps the position and the old tree on screen
                    shown = u to s
                    _path.value = emptyList()
                    if (cache[key] == null) emit(null)
                }
                val tree = cache[key] ?: build(u, s).also {
                    cache[key] = it // only a finished build is cached
                    cache.keys.retainAll { k -> k.first == u && k.third == n } // both sides of this player, this count
                }
                _path.value = tree.existingPrefix(_path.value)
                emit(tree)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Pages of [PAGE] PGNs, each parsed to the first plies and dropped before the next page loads. */
    private suspend fun build(user: String, side: Side): OpeningTree = withContext(compute) {
        val t = OpeningTree()
        var after = 0L
        while (true) {
            val rows = repo.explorerPage(user, side == Side.White, after, PAGE)
            if (rows.isEmpty()) break
            rows.forEach { t.addPgn(it.id, it.endTime, outcomeOf(it.result), it.pgn) }
            after = rows.last().id
            ensureActive()
        }
        t
    }
}
