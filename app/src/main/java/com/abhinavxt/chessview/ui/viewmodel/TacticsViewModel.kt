package com.abhinavxt.chessview.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.chess.sqIndex
import com.abhinavxt.chessview.data.database.LichessPuzzleDao
import com.abhinavxt.chessview.data.database.LichessPuzzleEntity
import com.abhinavxt.chessview.data.database.WoodpeckerCycleEntity
import com.abhinavxt.chessview.data.database.WoodpeckerDao
import com.abhinavxt.chessview.data.puzzles.LineStep
import com.abhinavxt.chessview.data.puzzles.NAMES
import com.abhinavxt.chessview.data.puzzles.PuzzleRating
import com.abhinavxt.chessview.data.puzzles.TacticsImportState
import com.abhinavxt.chessview.data.puzzles.mmss
import com.abhinavxt.chessview.data.puzzles.nextReview
import com.abhinavxt.chessview.data.puzzles.pickTheme
import com.abhinavxt.chessview.data.puzzles.startFen
import com.abhinavxt.chessview.data.puzzles.step
import com.abhinavxt.chessview.data.puzzles.idle
import com.abhinavxt.chessview.data.puzzles.themeName
import com.abhinavxt.chessview.data.puzzles.TacticsStats
import com.abhinavxt.chessview.data.puzzles.tacticsStats
import com.abhinavxt.chessview.data.puzzles.themeStats
import com.abhinavxt.chessview.data.puzzles.trainableThemes
import com.abhinavxt.chessview.data.puzzles.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlin.random.Random

enum class TPhase { IDLE, LOADING, ASK, CORRECT, WRONG, SOLVED, SHOWN, EMPTY, COMPLETE }

/** Everything the Lichess session screen draws; the screen never reads [LichessPuzzleEntity]. */
data class TacticsUi(
    val phase: TPhase = TPhase.IDLE,
    val fen: String = "",
    val flipped: Boolean = false,
    val highlight: Pair<Int, Int>? = null,
    val prompt: String = "",
    val rating: String = "",
    val title: String = "",
    val themes: String? = null, // hidden until the puzzle is answered, as they give the answer away
    val puzzleId: String = "",
    val locked: Boolean = false, // an animation is running
    val counted: Boolean = true, // false once the first attempt failed
    val retryable: Boolean = false, // EMPTY because the import failed
    val sessionSolved: Int = 0,
    val sessionMissed: Int = 0,
    val ratingChange: Int = 0, // this session, in displayed rating points
    val puzzleNo: Int = 0, // 1-based position in the session of [TACTICS_SESSION_SIZE]
    val solution: String? = null, // remaining line in SAN once revealed
    val history: String = "", // moves so far as numbered SAN, for blindfold play
    val puzzleOf: Int = TACTICS_SESSION_SIZE, // session length shown in the title
)

/** REVIEW serves only tried puzzles that are due; WOODPECKER walks a fixed set of [WOODPECKER_SIZE] in cycles. */
enum class TacticsMode { NORMAL, REVIEW, WOODPECKER }

const val TACTICS_SESSION_SIZE = 10
const val WOODPECKER_SIZE = 50
private const val WOODPECKER_WINDOW = 200
private const val DAY_MS = 86_400_000.0

private const val MAX_REVIEWS = 3
private val WINDOWS = listOf(150, 400, 5000)

private fun squares(uci: String) = sqIndex(uci.substring(0, 2)) to sqIndex(uci.substring(2, 4))

/** [ucis] played from [fen] as SAN, e.g. "Rxc8 Kh7"; stops at the first move that does not apply. */
internal fun sanLine(fen: String, ucis: List<String>): String {
    var p = Position.fromFen(fen)
    val out = ArrayList<String>()
    for (u in ucis) {
        try { out += p.uciToSan(u); p = p.play(u) } catch (_: IllegalArgumentException) { break }
    }
    return out.joinToString(" ")
}

/** [ucis] from [fen] as numbered SAN, e.g. "1… Nf6 2. Bxf7+"; stops at the first move that does not apply. */
internal fun numberedLine(fen: String, ucis: List<String>): String {
    var p = Position.fromFen(fen)
    val parts = fen.split(' ')
    var white = parts[1] == "w"
    var n = parts.getOrNull(5)?.toIntOrNull() ?: 1
    val out = ArrayList<String>()
    for ((i, u) in ucis.withIndex()) {
        val san = try { p.uciToSan(u) } catch (_: IllegalArgumentException) { break }
        p = p.play(u)
        out += (if (white) "$n. " else if (i == 0) "$n\u2026 " else "") + san
        if (!white) n++
        white = !white
    }
    return out.joinToString(" ")
}

/** Forgiving blindfold input: no spaces, "e8q"/"e8Q" promotions, and a lower-case n/r/q/k piece letter retried as upper case (never b: bxc3 is a pawn). */
internal fun sanCandidates(typed: String): List<String> {
    var s = typed.filterNot { it.isWhitespace() }
    Regex("^(.*[18])=?([qrbnQRBN])([+#!?]*)$").matchEntire(s)?.let { s = it.groupValues[1] + "=" + it.groupValues[2].uppercase() + it.groupValues[3] }
    val fixed = if (s.firstOrNull() in listOf('n', 'r', 'q', 'k')) s.replaceFirstChar { it.uppercaseChar() } else s
    return listOf(s, fixed).distinct()
}

class TacticsViewModel(
    private val dao: LichessPuzzleDao,
    private val importState: StateFlow<TacticsImportState>,
    private val startImport: () -> Unit,
    loadRating: () -> PuzzleRating,
    private val saveRating: (PuzzleRating) -> Unit,
    private val random: Random = Random.Default,
    private val now: () -> Long = System::currentTimeMillis,
    private val replyDelayMs: Long = 400,
    private val loadLastPlayed: () -> Long = { 0L },
    private val saveLastPlayed: (Long) -> Unit = {},
    private val boost: suspend () -> Map<String, Int> = { emptyMap() },
    private val woodpeckerDao: WoodpeckerDao? = null,
) : ViewModel() {
    /** First-run import progress, for the loading screen. */
    val importProgress: StateFlow<TacticsImportState> = importState

    private val _ui = MutableStateFlow(TacticsUi())
    val ui: StateFlow<TacticsUi> = _ui

    private var rating = loadRating()
        set(v) { field = v; _rating.value = v }
    private val _rating = MutableStateFlow(rating)

    /** Current tactics rating, for the Puzzles tab card. */
    val ratingFlow: StateFlow<PuzzleRating> = _rating

    /** Per-theme and overall stats for the Puzzles card and the themes screen. */
    @OptIn(FlowPreview::class)
    val stats: Flow<TacticsStats> = dao.observeAttempted()
        .debounce(500) // the attempts > 0 query re-fires on every insert batch during an import
        .map { rows -> tacticsStats(rows.map { Triple(it.themes, it.attempts, it.failures) }) }
        .flowOn(Dispatchers.Default)

    /** Tried puzzles due again, for the "Review due" card; read at subscription time. */
    val dueCount: Flow<Int> = flow { emitAll(dao.observeDueCount(now())) }

    /** Cycles of the latest Woodpecker set, oldest first, for the Puzzles card. */
    val woodpecker: Flow<List<WoodpeckerCycleEntity>> = woodpeckerDao?.observeLatestSet() ?: flowOf(emptyList())

    /** Retry after a failed first-run import. */
    fun retryImport() = startImport()
    private var theme: String? = null
    private var mode = TacticsMode.NORMAL
    private var sessionBoost: Map<String, Int>? = null // computed once per session, not per puzzle
    private var job: Job? = null
    private val served = HashSet<String>()
    private var reviews = 0
    private var solvedN = 0
    private var missedN = 0
    private var startRating = rating.display

    // current puzzle
    private var puzzle: LichessPuzzleEntity? = null
    private var moves = emptyList<String>()
    private var fen = ""      // position the solver is to move in
    private var idx = 1       // index of the solver's next expected move
    private var failed = false
    private var recorded = false
    private var played = emptyList<String>() // moves of the current puzzle from its start position
    private var shownAt = 0L
    private var cycle: WoodpeckerCycleEntity? = null // set only by a WOODPECKER session

    /** Starts a session unless one is running (rotation and process restore re-enter here). */
    fun ensureStarted(theme: String?, mode: TacticsMode = TacticsMode.NORMAL) {
        if (_ui.value.phase != TPhase.IDLE) return
        this.theme = theme
        this.mode = mode
        cycle = null; served.clear(); reviews = 0; sessionBoost = null
        resetSession()
        next()
    }

    private fun resetSession() { solvedN = 0; missedN = 0; startRating = rating.display }

    /** After the summary: ten more puzzles. */
    fun another() {
        if (_ui.value.phase != TPhase.COMPLETE) return
        resetSession(); reviews = 0
        next()
    }

    /** Back to idle; the next [ensureStarted] begins a fresh session. */
    fun end() {
        job?.cancel(); puzzle = null
        _ui.value = TacticsUi()
    }

    fun next() {
        job?.cancel()
        val c = cycle
        if (c != null && c.done >= c.puzzleIds.split(' ').size) {
            val n = c.puzzleIds.split(' ').size
            _ui.value = TacticsUi(phase = TPhase.COMPLETE, sessionSolved = c.solved, sessionMissed = c.done - c.solved, rating = ratingText(), title = "Cycle ${c.cycle} done: ${c.solved}/$n in ${mmss(c.elapsedMs)}")
            return
        }
        if (c == null && solvedN + missedN >= TACTICS_SESSION_SIZE) {
            _ui.value = TacticsUi(phase = TPhase.COMPLETE, sessionSolved = solvedN, sessionMissed = missedN, ratingChange = rating.display - startRating, rating = ratingText())
            return
        }
        _ui.value = TacticsUi(phase = TPhase.LOADING, title = "Preparing puzzles…", rating = ratingText())
        job = viewModelScope.launch {
            startImport()
            val s = importState.first { it is TacticsImportState.Done || it is TacticsImportState.Error }
            if (s is TacticsImportState.Error) { _ui.value = TacticsUi(phase = TPhase.EMPTY, title = s.message, retryable = true); return@launch }
            val p = pick()
            if (p == null) { _ui.value = TacticsUi(phase = TPhase.EMPTY, title = if (mode == TacticsMode.REVIEW) "No tactics reviews due" else "You have tried every puzzle here."); return@launch }
            load(p)
        }
    }

    private suspend fun pick(): LichessPuzzleEntity? {
        val t = now()
        if (mode == TacticsMode.WOODPECKER) return woodpeckerPick(t)
        if (mode == TacticsMode.REVIEW) {
            // The just-failed puzzle is due again at once, so skip what this session already served.
            return dao.dueReviews(t, served.size + 1).firstOrNull { it.id !in served }
        }
        if (reviews < MAX_REVIEWS) {
            // A just-failed puzzle is due again at once (box 0), so skip what this session already served.
            val due = theme?.let { dao.dueReviewsIn(it, t, served.size + 1) } ?: dao.dueReviews(t, served.size + 1)
            due.firstOrNull { it.id !in served }?.let { reviews++; return it }
        }
        val exclude = served.toList()
        val r = rating.display
        val fixed = theme
        if (fixed != null) return pickIn(fixed, r, exclude)
        val stats = themeStats(dao.observeAttempted().first().map { Triple(it.themes, it.attempts, it.failures) })
        val boosts = sessionBoost ?: boost().also { sessionBoost = it }
        val candidates = NAMES.keys.toMutableList()
        while (candidates.isNotEmpty()) {
            val th = pickTheme(stats, candidates, random, boosts) ?: return null
            pickIn(th, r, exclude)?.let { return it }
            candidates.remove(th) // exhausted for this rating, try another theme
        }
        return null
    }

    /** Resumes the latest cycle at `done`, starts the next cycle on the same ids once it is finished, or builds a new set. */
    private suspend fun woodpeckerPick(t: Long): LichessPuzzleEntity? {
        val w = woodpeckerDao ?: return null
        var c = w.latest()
        if (c == null) {
            c = startSet(w, t) ?: return null
        } else if (c.done >= c.puzzleIds.split(' ').size) {
            c = c.copy(cycle = c.cycle + 1, startedAt = t, finishedAt = null, done = 0, solved = 0, elapsedMs = 0).also { w.insert(it) }
        }
        cycle = c
        return dao.byId(c.puzzleIds.split(' ')[c.done])
    }

    private suspend fun startSet(w: WoodpeckerDao, t: Long): WoodpeckerCycleEntity? {
        val ids = dao.pickSet(rating.display - WOODPECKER_WINDOW, rating.display, WOODPECKER_SIZE).map { it.id }
        if (ids.isEmpty()) return null
        return WoodpeckerCycleEntity(t, 1, ids.joinToString(" "), t, null, 0, 0, 0).also { w.insert(it) }
    }

    /** Starts over with a fresh set (cycle 1); the Puzzles card asks first. */
    fun newWoodpeckerSet() {
        val w = woodpeckerDao ?: return
        viewModelScope.launch { startSet(w, now()) }
    }

    private suspend fun pickIn(theme: String, r: Int, exclude: List<String>): LichessPuzzleEntity? {
        for (w in WINDOWS) dao.pickNew(theme, r - w, r + w, exclude)?.let { return it }
        return null
    }

    private suspend fun load(p: LichessPuzzleEntity) {
        served += p.id
        puzzle = p; moves = p.moves.split(' '); failed = false; recorded = false; idx = 1; played = listOf(moves[0])
        _ui.value = TacticsUi(
            phase = TPhase.LOADING, fen = p.fen, flipped = p.fen.split(' ')[1] == "w", // the solver is the side not to move in p.fen
            rating = ratingText(p), puzzleId = p.id, puzzleNo = cycle?.let { it.done + 1 } ?: (solvedN + missedN + 1), puzzleOf = cycle?.puzzleIds?.split(' ')?.size ?: TACTICS_SESSION_SIZE, locked = true, prompt = "Get ready…",
        )
        delay(replyDelayMs + 100)
        fen = startFen(p.fen, moves[0])
        shownAt = now()
        _ui.value = _ui.value.copy(phase = TPhase.ASK, fen = fen, highlight = squares(moves[0]), locked = false, prompt = prompt(), history = numberedLine(p.fen, played))
    }

    private fun prompt() = "Find the best move for ${if (fen.split(' ')[1] == "w") "White" else "Black"}"

    private fun ratingText(p: LichessPuzzleEntity? = puzzle) =
        "Rating ${rating.display}${if (rating.provisional) " (provisional)" else ""}" + (p?.let { " · Puzzle ${it.rating}" } ?: "")

    private fun revealThemes() = puzzle?.let { p -> trainableThemes(p.themes).joinToString(", ") { themeName(it) } }

    fun submit(uci: String) {
        val p = puzzle ?: return
        val cur = _ui.value
        if (cur.phase != TPhase.ASK || cur.locked) return
        job = viewModelScope.launch {
            val before = fen
            val after = Position.fromFen(before).play(uci).fen
            when (val r = step(before, moves, idx, uci)) {
                LineStep.Wrong -> {
                    record(p, false)
                    _ui.value = cur.copy(phase = TPhase.WRONG, fen = after, highlight = squares(uci), locked = true, counted = false, rating = ratingText())
                    delay(600)
                    _ui.value = _ui.value.copy(fen = before, highlight = null, locked = false)
                }
                LineStep.Solved -> {
                    if (!failed) record(p, true)
                    played = played + uci
                    _ui.value = cur.copy(phase = TPhase.SOLVED, history = numberedLine(p.fen, played), fen = after, highlight = squares(uci), themes = revealThemes(), counted = !failed, rating = ratingText())
                }
                is LineStep.Continue -> {
                    _ui.value = cur.copy(phase = TPhase.CORRECT, fen = after, highlight = squares(uci), locked = true)
                    delay(replyDelayMs)
                    fen = Position.fromFen(after).play(r.reply).fen
                    idx += 2
                    played = played + uci + r.reply
                    _ui.value = _ui.value.copy(phase = TPhase.ASK, fen = fen, highlight = squares(r.reply), locked = false, history = numberedLine(p.fen, played))
                }
            }
        }
    }

    /** Blindfold input: false if [san] is not a legal move here (nothing is judged or counted). */
    fun submitSan(san: String): Boolean {
        val pos = Position.fromFen(fen)
        val uci = sanCandidates(san).firstNotNullOfOrNull { try { pos.sanToUci(it) } catch (_: IllegalArgumentException) { null } } ?: return false
        submit(uci)
        return true
    }

    /** Blindfold: looking at the pieces counts as a miss. */
    fun peek() {
        val p = puzzle ?: return
        val cur = _ui.value
        if (cur.locked || cur.phase !in setOf(TPhase.ASK, TPhase.WRONG)) return
        _ui.value = cur.copy(counted = false)
        job = viewModelScope.launch { record(p, false); _ui.value = _ui.value.copy(rating = ratingText()) }
    }

    fun tryAgain() {
        if (_ui.value.phase == TPhase.WRONG && !_ui.value.locked) _ui.value = _ui.value.copy(phase = TPhase.ASK, highlight = null)
    }

    /** Plays the rest of the line. Revealing before solving counts as a failure. */
    fun showSolution() {
        val p = puzzle ?: return
        val cur = _ui.value
        if (cur.locked || cur.phase !in setOf(TPhase.ASK, TPhase.WRONG)) return
        _ui.value = cur.copy(phase = TPhase.SHOWN, fen = fen, locked = true, counted = false, themes = revealThemes(), solution = sanLine(fen, moves.drop(idx)))
        job = viewModelScope.launch {
            record(p, false)
            _ui.value = _ui.value.copy(rating = ratingText())
            var i = idx
            while (i < moves.size) {
                fen = Position.fromFen(fen).play(moves[i]).fen
                _ui.value = _ui.value.copy(fen = fen, highlight = squares(moves[i]))
                i++
                if (i < moves.size) delay(replyDelayMs)
            }
            _ui.value = _ui.value.copy(locked = false)
        }
    }

    /** First result per puzzle only: it alone feeds the rating and the Leitner box; retries are practice. */
    private suspend fun record(p: LichessPuzzleEntity, solved: Boolean) {
        if (!solved) failed = true
        if (recorded) return
        recorded = true
        if (solved) solvedN++ else missedN++
        val t = now()
        val (box, dueAt) = nextReview(p.box, solved, t)
        // One uninterrupted step: the rating is persisted only once the DB write has succeeded.
        withContext(NonCancellable) {
            dao.recordResult(p.id, if (solved) 0 else 1, if (solved) "SOLVED" else "FAILED", t, box, dueAt)
            if (p.attempts == 0) {
                val last = loadLastPlayed()
                val idle = if (last > 0) rating.idle(((t - last) / DAY_MS).coerceAtLeast(0.0)) else rating
                rating = idle.update(p.rating, solved)
                saveRating(rating)
                saveLastPlayed(t)
            }
            cycle?.let { c ->
                val d = c.done + 1
                val n = c.copy(done = d, solved = c.solved + if (solved) 1 else 0, elapsedMs = c.elapsedMs + (t - shownAt).coerceAtLeast(0), finishedAt = if (d >= c.puzzleIds.split(' ').size) t else null)
                woodpeckerDao?.update(n); cycle = n
            }
        }
    }
}
