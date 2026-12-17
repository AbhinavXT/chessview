package com.abhinavxt.chessview.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.chess.forkTargets
import com.abhinavxt.chessview.chess.materialSwing
import com.abhinavxt.chessview.data.analysis.Cause
import com.abhinavxt.chessview.data.analysis.insight
import com.abhinavxt.chessview.data.analysis.parseClassification
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import com.abhinavxt.chessview.chess.sqIndex
import com.abhinavxt.chessview.data.database.GameDao
import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.PuzzleDao
import com.abhinavxt.chessview.data.database.PuzzleEntity
import com.abhinavxt.chessview.data.database.PuzzleStats
import com.abhinavxt.chessview.data.insights.toMyGames
import com.abhinavxt.chessview.data.puzzles.GroupBy
import com.abhinavxt.chessview.data.puzzles.PuzzleGroup
import com.abhinavxt.chessview.data.puzzles.RECENT_GAMES
import com.abhinavxt.chessview.data.puzzles.Recommendation
import com.abhinavxt.chessview.data.puzzles.boostsOf
import com.abhinavxt.chessview.data.puzzles.groupPuzzles
import com.abhinavxt.chessview.data.puzzles.recommend
import com.abhinavxt.chessview.data.puzzles.sessionFrom
import com.abhinavxt.chessview.data.puzzles.Verdict
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.abhinavxt.chessview.data.puzzles.judge
import com.abhinavxt.chessview.ui.components.bestLine
import com.abhinavxt.chessview.data.puzzles.nextReview
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

const val SESSION_SIZE = 10

enum class Phase { ASK, CORRECT, WRONG, SHOWN }

/** Where the user is in the session; lives here so it survives navigation and rotation. */
data class Cursor(val index: Int = 0, val phase: Phase = Phase.ASK, val played: String? = null, val hints: Int = 0)

/** One rung of the hint ladder: [text], and the squares to ring (from, from for the piece rung; from, to for the square rung). */
data class Hint(val text: String, val highlight: Pair<Int, Int>?)

const val MAX_HINT = 3 // 1 idea (free), 2 piece, 3 square; from 2 the puzzle counts as missed
const val FREE_HINTS = 1

/** Why I missed it; saved as [PuzzleEntity.myReason]. */
enum class MissReason(val label: String) {
    DIDNT_SEE_REPLY("Didn't see their reply"), MISJUDGED("Saw it, misjudged it"), SHORT_OF_TIME("Short of time"), DIDNT_KNOW_PATTERN("Didn't know the pattern"),
}

/** What the lesson card shows for one puzzle; lines are UCI from [allowedFen] and [betterFen]. */
data class Lesson(
    val title: String, val cause: Cause?, val facts: List<String>, val tip: String?,
    val allowedFen: String, val allowed: List<String>, val betterFen: String, val better: List<String>,
)

private val CAUSE_LABEL = mapOf(
    Cause.HUNG_PIECE to "Hung piece", Cause.IGNORED_THREAT to "Ignored a threat", Cause.LAST_MOVE_BLINDNESS to "Missed the last move",
    Cause.ALLOWED_TACTIC to "Allowed a tactic", Cause.MISSED_TACTIC to "Missed a tactic", Cause.BAD_TRADE to "Bad trade", Cause.POSITIONAL to "Positional slip",
)
fun causeLabel(c: Cause?) = CAUSE_LABEL[c]

private val PIECE = mapOf('P' to "pawn", 'N' to "knight", 'B' to "bishop", 'R' to "rook", 'Q' to "queen", 'K' to "king")

/** The first, free hint: the kind of idea in [solution], from the position alone. */
fun hintIdea(fen: String, solution: String, pv: List<String>): String = try {
    val pos = Position.fromFen(fen)
    val line = if (pv.firstOrNull() == solution) pv else listOf(solution) + pv
    val end = line.fold(pos) { p, m -> p.play(m) }
    when {
        end.isCheck() && end.legalMoves().isEmpty() -> "There's a forced mate."
        forkTargets(pos, solution).size >= 2 -> "There's a fork."
        (materialSwing(fen, line, 6) ?: 0) >= 2 -> "You can win material."
        else -> "Look for checks, captures and threats."
    }
} catch (_: RuntimeException) { "Look for checks, captures and threats." }

/** Pure lesson for [p] from the stored rows of its game; no engine. */
fun lessonOf(p: PuzzleEntity, plies: List<PlyAnalysisEntity>): Lesson {
    val before = plies.getOrNull(p.ply)
    val after = plies.getOrNull(p.ply + 1)
    val ins = if (before == null || after == null) null
    else try { insight(plies.getOrNull(p.ply - 1), before, after, parseClassification(p.classification), null, null) } catch (_: RuntimeException) { null }
    val played = sanOrUci(p.fen, p.played)
    return Lesson(
        "Why $played${mark(p.classification)} was a mistake", ins?.cause?.takeIf { it != Cause.UNKNOWN }, ins?.lines.orEmpty(), ins?.tip,
        playOrNull(p.fen, p.played), ins?.refutation.orEmpty(), p.fen, p.pv.split(' ').filter { it.isNotEmpty() },
    )
}

/** Everything the session screen draws for one puzzle; the screen never reads [PuzzleEntity]. */
data class PuzzleCard(
    val fen: String,
    val flipped: Boolean,
    val prompt: String,
    val highlight: Pair<Int, Int>?,
    val gameUrl: String?,
    val gamePly: Int?,
)

/** What to show after a move or after "Show solution". [fenAfter] is the board with the move played. */
data class PuzzleOutcome(
    val verdict: Verdict?, // null for a revealed solution
    val correct: Boolean,
    val title: String,
    val detail: String?,
    val fenAfter: String,
    val highlight: Pair<Int, Int>?,
)

private fun squares(uci: String) = if (uci.length >= 4) sqIndex(uci.substring(0, 2)) to sqIndex(uci.substring(2, 4)) else null

private fun mark(c: String) = if (c == "BLUNDER") "??" else "?"

private fun playOrNull(fen: String, uci: String) = try { Position.fromFen(fen).play(uci).fen } catch (_: IllegalArgumentException) { fen }

private fun sanOrUci(fen: String, uci: String) = try { Position.fromFen(fen).uciToSan(uci) } catch (_: IllegalArgumentException) { uci }

/** The queue is a snapshot taken at the start: answering never changes it. */
class PuzzleSession(val id: Int, val puzzles: List<PuzzleEntity>, val games: Map<Long, GameEntity>) {
    val cards: List<PuzzleCard> = puzzles.map { p ->
        val g = games[p.gameId]
        val flipped = p.fen.split(' ').getOrNull(1) == "b"
        val move = p.fen.split(' ').getOrNull(5)?.toIntOrNull() ?: (p.ply / 2 + 1)
        val opp = g?.let { if (flipped) it.whiteUsername else it.blackUsername }
        val prompt = "Move $move" + (opp?.let { " vs $it" } ?: "") + " · You played ${sanOrUci(p.fen, p.played)}${mark(p.classification)} " +
            "(${p.classification.lowercase()}). Find a better move."
        PuzzleCard(p.fen, flipped, prompt, squares(p.played), g?.url, p.ply + 1) // the review shows the position after the move at ply+1
    }

    /** Pure: the same answer always maps to the same outcome. */
    fun outcome(index: Int, uci: String): PuzzleOutcome {
        val p = puzzles[index]
        val v = judge(p.solution, p.accepted.split(' '), p.played, uci)
        val ok = v == Verdict.CORRECT_BEST || v == Verdict.CORRECT_OK
        val (title, detail) = when (v) {
            Verdict.CORRECT_BEST -> "Correct" to line(p)?.let { "Line: $it" }
            Verdict.CORRECT_OK -> "Correct" to "Best was ${sanOrUci(p.fen, p.solution)}"
            Verdict.PLAYED -> "That's the move you played" to null
            Verdict.WRONG -> "Not quite" to null
        }
        return PuzzleOutcome(v, ok, title, detail, playOrNull(p.fen, uci), squares(uci))
    }

    /** Pure: the hint at [level] (1..[MAX_HINT]) for puzzle [index]. */
    fun hint(index: Int, level: Int): Hint? {
        val p = puzzles[index]
        val sq = squares(p.solution) ?: return null
        val name = Position.fromFen(p.fen).pieceAt(p.solution.substring(0, 2))?.let { PIECE[it.uppercaseChar()] } ?: "piece"
        return when (level) {
            1 -> Hint(hintIdea(p.fen, p.solution, p.pv.split(' ').filter { it.isNotEmpty() }), null)
            2 -> Hint("Use your $name.", sq.first to sq.first)
            3 -> Hint("${name.replaceFirstChar { it.uppercase() }} to which square?", sq)
            else -> null
        }
    }

    private fun line(p: PuzzleEntity) = bestLine(p.fen, p.pv).takeIf { it.isNotEmpty() }
    fun solution(index: Int): PuzzleOutcome {
        val p = puzzles[index]
        return PuzzleOutcome(null, false, "Best move: ${sanOrUci(p.fen, p.solution)}", line(p)?.let { "Line: $it" }, playOrNull(p.fen, p.solution), squares(p.solution))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class PuzzlesViewModel(
    private val puzzleDao: PuzzleDao,
    private val gameDao: GameDao,
    private val active: StateFlow<String>,
    private val host: AnalysisHost,
    private val backfill: suspend (List<GameEntity>) -> Unit,
    private val claimBackfill: (String) -> Boolean,
    private val appScope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val statsAt = MutableStateFlow(now())
    private var statsUser: String? = null

    /** Re-subscribed by [refresh], since "due" is relative to the time of subscription. */
    val stats: StateFlow<PuzzleStats?> = combine(statsAt, active, ::Pair).flatMapLatest { (at, u) ->
        flow {
            if (u != statsUser) { statsUser = u; emit(null) } // never show the previous player's numbers
            emitAll(puzzleDao.observeStats(at, u))
        }
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Tried puzzles due again, for the "Review due" card. */
    val dueReviews: StateFlow<Int> = combine(statsAt, active, ::Pair).flatMapLatest { (at, u) -> puzzleDao.observeDueReviewCount(at, u) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** My puzzles grouped three ways plus recommendations, rebuilt on [refresh]; null while loading. */
    data class Organised(val groups: Map<GroupBy, List<PuzzleGroup>>, val recommendations: List<Recommendation>)

    val organised: StateFlow<Organised?> = combine(statsAt, active, ::Pair).flatMapLatest { (at, u) ->
        flow { emit(organise(u, at)) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // Recommendations come from the kind and phase stored on my puzzles (no re-explaining of stored rows), over the
    // puzzles of the 50 most recent games that have any, so a game analysed with no mistakes does not count.
    private suspend fun organise(u: String, at: Long): Organised = withContext(Dispatchers.Default) {
        val mine = puzzleDao.mine(u)
        val games = gameDao.observeGames(u).first().toMyGames(u).associateBy { it.entity.id }
        val recent = mine.map { it.gameId }.distinct().sortedByDescending { games[it]?.endTime ?: 0L }.take(RECENT_GAMES).toSet()
        val inRecent = mine.filter { it.gameId in recent }
        val recs = recommend(
            inRecent.mapNotNull { it.kind }.groupingBy { it }.eachCount(),
            inRecent.mapNotNull { it.phase }.groupingBy { it }.eachCount(),
            inRecent.mapNotNull { it.cause }.groupingBy { it }.eachCount(),
        )
        Organised(GroupBy.entries.associateWith { groupPuzzles(mine, it, at) { id -> games[id]?.openingFamily } }, recs)
    }

    /** Mistake counts for the recommended themes, used to weight the Lichess theme picker. */
    suspend fun boosts(): Map<String, Int> = boostsOf(organise(active.value, now()).recommendations)

    val batch: StateFlow<BatchProgress?> = host.batch

    /** Games a batch would analyse right now (at most [BATCH_SIZE]). */
    val pending = MutableStateFlow(0)

    /** Puzzle total when the current batch started; null when there is no batch result to report. */
    private val baseline = MutableStateFlow<Int?>(null)

    /** Puzzles created by the batch that just ran; null when none to report. */
    val newPuzzles: StateFlow<Int?> = combine(stats, baseline) { s, b -> b?.let { ((s?.total ?: 0) - it).coerceAtLeast(0) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // Pending count goes stale when a batch finishes or is cancelled, whichever screen is showing.
        viewModelScope.launch { batch.map { it?.finished }.distinctUntilChanged().collect { refresh() } }
        viewModelScope.launch { active.drop(1).collect { onTabShown() } }
    }

    /** Call when the tab is shown: backfills once per process per player, then re-reads the counts. */
    fun onTabShown() {
        val u = active.value
        if (claimBackfill(u)) appScope.launch {
            try {
                backfill(gameDao.observeGames(u).first())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("PuzzlesViewModel", "Backfill failed", e)
            }
        }
        baseline.value = null // leaving and returning dismisses the last batch result
        refresh()
    }

    fun refresh() {
        statsAt.value = now()
        viewModelScope.launch { pending.value = gameDao.unanalysed(active.value, BATCH_SIZE).size }
    }

    fun startBatch() {
        baseline.value = stats.value?.total ?: 0
        viewModelScope.launch { host.startBatch(gameDao.unanalysed(active.value, BATCH_SIZE)) }
    }

    fun cancelBatch() {
        baseline.value = null
        host.cancelBatch()
    }

    private val _session = MutableStateFlow<PuzzleSession?>(null)
    val session: StateFlow<PuzzleSession?> = _session

    /** First-answer result per queue index: true = solved. */
    private val _results = MutableStateFlow<Map<Int, Boolean>>(emptyMap())
    val results: StateFlow<Map<Int, Boolean>> = _results

    private val _cursor = MutableStateFlow(Cursor())
    val cursor: StateFlow<Cursor> = _cursor

    private var sessionCount = 0
    private var starting = false

    /** Loads the queue (lowest box first), then calls [onReady]; [practise] ignores due dates. */
    fun startSession(practise: Boolean, onReady: () -> Unit = {}) = start(onReady) {
        puzzleDao.due(if (practise) Long.MAX_VALUE else now(), SESSION_SIZE, active.value)
    }

    /** A session of puzzles I have already tried and that are due again. */
    fun startReview(onReady: () -> Unit = {}) = start(onReady) { puzzleDao.dueReviews(now(), SESSION_SIZE, active.value) }

    /** A session of [SESSION_SIZE] from one group: due first, then practice. */
    fun startGroupSession(group: PuzzleGroup, onReady: () -> Unit = {}) = start(onReady) {
        // Re-read so box and dueAt are current, not the snapshot the list was built from.
        val keys = group.puzzles.map { it.gameId to it.ply }.toSet()
        sessionFrom(puzzleDao.mine(active.value).filter { (it.gameId to it.ply) in keys }, now(), SESSION_SIZE)
    }

    private fun start(onReady: () -> Unit, load: suspend () -> List<PuzzleEntity>) {
        if (starting) return // a double tap must not start (and navigate) twice
        starting = true
        viewModelScope.launch {
          try {
            val queue = load()
            val games = gameDao.observeGames(active.value).first().filter { g -> queue.any { it.gameId == g.id } }.associateBy { it.id }
            _results.value = emptyMap()
            _reasons.value = emptyMap()
            _cursor.value = Cursor()
            _session.value = PuzzleSession(++sessionCount, queue, games)
            onReady()
          } finally {
            starting = false
          }
        }
    }

    /** Answers the current puzzle and moves the cursor to CORRECT or WRONG. */
    fun submit(uci: String): PuzzleOutcome {
        val out = answer(_cursor.value.index, uci)
        _cursor.value = _cursor.value.copy(phase = if (out.correct) Phase.CORRECT else Phase.WRONG, played = uci)
        return out
    }

    /** Reveals the next hint rung. From the piece rung on, the puzzle counts as missed (a first-try solve is the only thing that moves a box). */
    fun hint() {
        val s = _session.value ?: return
        val c = _cursor.value
        val level = (c.hints + 1).coerceAtMost(MAX_HINT)
        _cursor.value = c.copy(hints = level)
        if (level > FREE_HINTS) record(s, c.index, false)
    }

    private val lessons = HashMap<Pair<Int, Int>, Lesson>()
    private val _reasons = MutableStateFlow<Map<Int, MissReason?>>(emptyMap())

    /** The lesson for puzzle [index], read from the stored rows of its game (cached per session). */
    suspend fun lesson(index: Int): Lesson? {
        val s = _session.value ?: return null
        val p = s.puzzles.getOrNull(index) ?: return null
        lessons[s.id to index]?.let { return it }
        return withContext(Dispatchers.Default) { lessonOf(p, host.dao.plies(p.gameId)) }.also { lessons[s.id to index] = it }
    }

    /** My saved reason for puzzle [index] (an edit made this session wins over the stored one). */
    fun reasonFor(index: Int, reasons: Map<Int, MissReason?>): MissReason? =
        if (index in reasons) reasons[index] else _session.value?.puzzles?.getOrNull(index)?.myReason?.let { n -> MissReason.entries.firstOrNull { it.name == n } }

    val reasons: StateFlow<Map<Int, MissReason?>> = _reasons

    private var reasonJob: Job? = null

    fun setReason(index: Int, reason: MissReason?) {
        val p = _session.value?.puzzles?.getOrNull(index) ?: return
        _reasons.value += index to reason
        reasonJob?.cancel()
        reasonJob = viewModelScope.launch { puzzleDao.setReason(p.gameId, p.ply, reason?.name) }
    }

    fun tryAgain() { _cursor.value = _cursor.value.copy(phase = Phase.ASK, played = null) }

    /** Revealing the solution before a first answer counts as a failure. */
    fun showSolution() {
        val i = _cursor.value.index
        val s = _session.value ?: return
        record(s, i, false)
        _cursor.value = _cursor.value.copy(phase = Phase.SHOWN, played = null)
    }

    fun next() { _cursor.value = Cursor(_cursor.value.index + 1) }

    /** Judges [uci] for puzzle [index]. Only the first answer to a puzzle is recorded; later ones are practice. */
    fun answer(index: Int, uci: String): PuzzleOutcome {
        val s = _session.value ?: error("No session")
        val out = s.outcome(index, uci)
        record(s, index, out.correct)
        return out
    }

    private fun record(s: PuzzleSession, index: Int, correct: Boolean) {
        val p = s.puzzles[index]
        synchronized(this) {
            if (index in _results.value) return
            _results.value += index to correct
        }
        val t = now()
        val (box, dueAt) = nextReview(p.box, correct, t)
        viewModelScope.launch {
            puzzleDao.recordResult(p.gameId, p.ply, if (correct) 0 else 1, if (correct) "SOLVED" else "FAILED", t, box, dueAt)
        }
    }
}
