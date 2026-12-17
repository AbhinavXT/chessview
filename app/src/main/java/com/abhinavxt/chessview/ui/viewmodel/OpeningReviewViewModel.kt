package com.abhinavxt.chessview.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.chess.sqIndex
import com.abhinavxt.chessview.data.database.GameDao
import com.abhinavxt.chessview.data.database.OpeningCardDao
import com.abhinavxt.chessview.data.database.OpeningCardEntity
import com.abhinavxt.chessview.data.puzzles.Verdict
import com.abhinavxt.chessview.data.puzzles.judge
import com.abhinavxt.chessview.data.puzzles.nextReview
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

const val OPENING_SESSION_SIZE = 10
const val LEAD_IN_MS = 400L // per ply

enum class OPhase { IDLE, LEAD_IN, ASK, WRONG, CORRECT, SHOWN, DONE }

data class OpeningUi(
    val phase: OPhase = OPhase.IDLE,
    val index: Int = 0,
    val total: Int = 0,
    val fen: String = "",
    val flipped: Boolean = false,
    val prompt: String = "",
    val message: String? = null,
    val highlight: Pair<Int, Int>? = null,
    val solved: Int = 0,
    val gameUrl: String? = null,
    val gamePly: Int? = null,
)

/** Fens after each move of [path] (SAN, from the standard start), or empty when it does not reach [fen]'s placement. */
fun leadInFens(path: String, fen: String): List<String> = try {
    var p = Position.START
    val out = path.split(' ').filter { it.isNotEmpty() }.map { san -> p = p.play(p.sanToUci(san)); p.fen }
    if (out.lastOrNull()?.substringBefore(' ') == fen.substringBefore(' ') || (out.isEmpty() && fen.substringBefore(' ') == Position.START.fen.substringBefore(' '))) out else emptyList()
} catch (_: RuntimeException) { emptyList() }

private fun squares(uci: String) = if (uci.length >= 4) sqIndex(uci.substring(0, 2)) to sqIndex(uci.substring(2, 4)) else null
private fun san(fen: String, uci: String) = try { Position.fromFen(fen).uciToSan(uci) } catch (_: RuntimeException) { uci }
private fun after(fen: String, uci: String) = try { Position.fromFen(fen).play(uci).fen } catch (_: RuntimeException) { fen }

@OptIn(ExperimentalCoroutinesApi::class)
class OpeningReviewViewModel(
    private val dao: OpeningCardDao,
    private val gameDao: GameDao,
    private val active: StateFlow<String>,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    /** Cards due now for the active player (re-subscribed whenever a collector returns). */
    private val countAt = MutableStateFlow(now())
    fun refresh() { countAt.value = now() }

    val dueCount: StateFlow<Int> = combine(countAt, active, ::Pair).flatMapLatest { (at, u) -> dao.observeDueCount(at, u) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _ui = MutableStateFlow(OpeningUi())
    val ui: StateFlow<OpeningUi> = _ui

    private var queue = emptyList<OpeningCardEntity>()
    private var urls = emptyMap<Long, String>()
    private val results = mutableMapOf<Int, Boolean>() // first answer per queue index: true = solved
    private var job: Job? = null

    private val card get() = queue[_ui.value.index]
    private val accepted get() = card.accepted.split(' ').filter { it.isNotEmpty() }

    /** Starts a session unless one is running; [end] resets it. */
    fun ensureStarted() {
        if (_ui.value.phase != OPhase.IDLE) return
        _ui.value = OpeningUi(phase = OPhase.LEAD_IN)
        job = viewModelScope.launch {
            val user = active.value
            queue = dao.due(now(), user, OPENING_SESSION_SIZE)
            urls = if (queue.isEmpty()) emptyMap() else gameDao.observeGames(user).first().associate { it.id to it.url }
            results.clear()
            show(0)
        }
    }

    fun end() {
        job?.cancel(); queue = emptyList()
        _ui.value = OpeningUi()
    }

    private fun show(i: Int) {
        job?.cancel()
        if (i >= queue.size) { _ui.value = OpeningUi(OPhase.DONE, i, queue.size, solved = solved()); return }
        val c = queue[i]
        val flipped = c.fen.split(' ').getOrNull(1) == "b"
        val move = c.fen.split(' ').getOrNull(5)?.toIntOrNull() ?: (c.ply / 2 + 1)
        val prompt = "You went wrong here on move $move: you played ${san(c.fen, c.played)}${if (c.classification == "BLUNDER") "??" else "?"} " +
            "(${c.classification.lowercase()}). Find a better move."
        val steps = leadInFens(c.path, c.fen)
        _ui.value = OpeningUi(OPhase.LEAD_IN, i, queue.size, steps.firstOrNull() ?: c.fen, flipped, prompt, solved = solved(), gameUrl = urls[c.gameId], gamePly = c.ply + 1)
        job = viewModelScope.launch {
            // The last step is the card position itself.
            for (f in steps.drop(1) + c.fen) { delay(LEAD_IN_MS); _ui.value = _ui.value.copy(fen = f) }
            _ui.value = _ui.value.copy(phase = OPhase.ASK)
        }
    }

    private fun solved() = results.values.count { it }

    /** Judges a move on the board; only the first answer to a card moves its box. */
    fun submit(uci: String) {
        val s = _ui.value
        if (s.phase != OPhase.ASK) return
        val acc = accepted
        val v = judge(acc.first(), acc, card.played, uci)
        val ok = v == Verdict.CORRECT_BEST || v == Verdict.CORRECT_OK
        record(s.index, ok)
        _ui.value = if (ok) s.copy(
            phase = OPhase.CORRECT, fen = after(card.fen, uci), highlight = squares(uci), solved = solved(),
            message = if (v == Verdict.CORRECT_OK) "Correct. Best was ${san(card.fen, acc.first())}" else "Correct",
        ) else s.copy(phase = OPhase.WRONG, message = if (v == Verdict.PLAYED) "That's the move you played" else "Not quite")
    }

    fun tryAgain() { _ui.value = _ui.value.copy(phase = OPhase.ASK, message = null) }

    fun showSolution() {
        val s = _ui.value
        if (s.phase != OPhase.ASK && s.phase != OPhase.WRONG) return
        record(s.index, false)
        val best = accepted.first()
        _ui.value = s.copy(phase = OPhase.SHOWN, fen = after(card.fen, best), highlight = squares(best), message = "Best move: ${san(card.fen, best)}")
    }

    fun next() { if (_ui.value.phase == OPhase.CORRECT || _ui.value.phase == OPhase.SHOWN) show(_ui.value.index + 1) }

    private fun record(index: Int, ok: Boolean) {
        if (index in results) return
        results[index] = ok
        val c = queue[index]
        val t = now()
        val (box, dueAt) = nextReview(c.box, ok, t)
        viewModelScope.launch { dao.recordResult(c.username, c.fen, if (ok) 0 else 1, if (ok) "SOLVED" else "FAILED", t, box, dueAt) }
    }
}
