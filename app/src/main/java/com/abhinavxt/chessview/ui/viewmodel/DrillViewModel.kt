package com.abhinavxt.chessview.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.chess.sqIndex
import com.abhinavxt.chessview.data.analysis.rateTry
import com.abhinavxt.chessview.data.learn.DRILLS
import com.abhinavxt.chessview.data.learn.Drill
import com.abhinavxt.chessview.data.learn.DrillOutcome
import com.abhinavxt.chessview.data.learn.drillOutcome
import com.abhinavxt.chessview.data.learn.evalText
import com.abhinavxt.chessview.data.learn.myWinPercent
import com.abhinavxt.chessview.data.learn.slipMessage
import com.abhinavxt.chessview.engine.EngineEval
import com.abhinavxt.chessview.engine.SearchLimits
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** [eval] is the engine's view of [fen] with the player to move (best move in bestMove); null while thinking. */
data class DrillState(
    val drill: Drill, val fen: String, val plies: Int, val last: Pair<Int, Int>? = null,
    val eval: EngineEval? = null, val busy: Boolean = true, val feedback: String? = null,
    val outcome: DrillOutcome? = null, val error: Boolean = false,
) { val myWhite get() = drill.fen.split(' ')[1] == "w" }

class DrillViewModel(
    /** The shared engine's top lines (one engine process, serialised there); never called on the main thread. */
    private val lines: suspend (String, SearchLimits, ((List<EngineEval>) -> Unit)?) -> List<EngineEval>,
    private val drills: List<Drill> = DRILLS,
) : ViewModel() {
    private val _state = MutableStateFlow<DrillState?>(null)
    val state: StateFlow<DrillState?> = _state
    private val undo = ArrayDeque<DrillState>() // states with the player to move, for Try again
    private var job: Job? = null

    fun open(id: String) {
        if (_state.value?.drill?.id == id) return // also across rotation, which re-opens a finished drill
        drills.firstOrNull { it.id == id }?.let(::begin)
    }

    fun restart() { _state.value?.drill?.let(::begin) }

    private fun begin(d: Drill) {
        undo.clear()
        _state.value = DrillState(d, d.fen, 0)
        run { analyseHere() }
    }

    private fun run(onError: () -> Unit = { _state.value = _state.value?.copy(busy = false, error = true) }, block: suspend () -> Unit) {
        job?.cancel()
        job = viewModelScope.launch {
            try { block() } catch (e: CancellationException) { throw e } catch (_: Exception) { onError() }
        }
    }

    /** The screen was left: stop searching, and undo a move whose reply never came so the player is to move on return. */
    fun leave() {
        job?.cancel()
        val s = _state.value ?: return
        if (!s.busy) return
        _state.value = undo.removeLastOrNull()
    }

    private suspend fun top(fen: String) = lines(fen, SearchLimits.REVIEW, null).first()

    private suspend fun analyseHere() {
        val s = _state.value ?: return
        _state.value = s.copy(eval = top(s.fen), busy = false, error = false)
    }

    fun retryEngine() {
        val s = _state.value ?: return
        if (s.eval != null) { _state.value = s.copy(error = false); return } // rolled back to the player's turn
        _state.value = s.copy(busy = true, error = false)
        run { analyseHere() }
    }

    fun move(uci: String) {
        val s = _state.value ?: return
        val cur = s.eval
        if (s.busy || s.outcome != null || s.feedback != null || cur == null) return
        val d = s.drill
        val next = try { Position.fromFen(s.fen).play(uci) } catch (_: IllegalArgumentException) { return }
        val plies = s.plies + 1
        undo.addLast(s)
        _state.value = s.copy(fen = next.fen, plies = plies, last = sqIndex(uci.take(2)) to sqIndex(uci.substring(2, 4)), eval = null, busy = true)
        // A failed search takes the move back, so input is only ever accepted with the player to move.
        run(onError = { _state.value = undo.removeLastOrNull()?.copy(error = true) ?: _state.value?.copy(busy = false, error = true) }) {
            val promoted = uci.length == 5
            drillOutcome(d, next.fen, plies, s.myWhite, promoted, null)?.takeIf { it != DrillOutcome.LIMIT } // the limit needs the score
                ?.let { finish(it); return@run }
            val after = top(next.fen)
            val win = myWinPercent(after, s.myWhite)
            val rating = rateTry(s.fen, cur.cpWhite to cur.mateWhite, cur.bestMove, uci, after.cpWhite to after.mateWhite, after.depth, true)
            slipMessage((rating ?: error("no rating")).cls, myWinPercent(cur, s.myWhite), win, evalText(after, s.myWhite))?.let {
                _state.value = _state.value?.copy(feedback = it, busy = false); return@run
            }
            drillOutcome(d, next.fen, plies, s.myWhite, promoted, win)?.let { finish(it); return@run }
            val reply = after.bestMove ?: error("no reply") // unusable engine output takes the move back like a crash
            val after2 = next.play(reply)
            val plies2 = plies + 1
            val out = drillOutcome(d, after2.fen, plies2, s.myWhite, false, win)
            val l = reply.let { sqIndex(it.take(2)) to sqIndex(it.substring(2, 4)) }
            // The reply is the engine's best, so the score is unchanged and its next pv move is the best answer here.
            val here = if (out != null || after.pv.size >= 2) after.copy(bestMove = after.pv.getOrNull(1), pv = after.pv.drop(2)) else top(after2.fen)
            _state.value = _state.value?.copy(fen = after2.fen, plies = plies2, last = l, eval = here, busy = false, outcome = out)
        }
    }

    private fun finish(o: DrillOutcome) {
        _state.value = _state.value?.copy(busy = false, outcome = o)
    }

    /** Undoes the move that was warned about. */
    fun tryAgain() {
        if (_state.value?.feedback == null) return
        undo.removeLastOrNull()?.let { _state.value = it }
    }

    /** Takes the warned move back and plays the engine's best move for the player instead. */
    fun showBest() {
        if (_state.value?.feedback == null) return
        val prev = undo.removeLastOrNull() ?: return
        _state.value = prev
        prev.eval?.bestMove?.let(::move)
    }
}
