package com.abhinavxt.chessview.ui.components

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.chess.sqName

/** What a [ChessBoard] needs for tap-tap input: pass [selected], [targets] and [onTap] straight through. */
class BoardInputState(val selected: Int?, val targets: Set<Int>, val onTap: ((Int) -> Unit)?)

/**
 * Tap-to-move for the position [fen]: selection, legal targets, the promotion picker and the "no legal moves" toast.
 * [onMove] gets the UCI move. [onTap] is null while [enabled] is false or the picker is open.
 */
@Composable
fun rememberBoardInput(fen: String, enabled: Boolean, onMove: (String) -> Unit): BoardInputState {
    val context = LocalContext.current
    // One handler per position: a bound reference to it changes with fen, so the board never taps a stale position.
    val h = remember(fen) { TapHandler(fen) }
    h.onMove = onMove
    h.noMoves = { Toast.makeText(context, "No legal moves for that piece", Toast.LENGTH_SHORT).show() }
    h.promo?.let { (f, t) -> PromotionPicker(f, t, { h.promo = null; onMove(it) }, { h.promo = null }) }
    return BoardInputState(h.selected, h.targets, if (enabled && h.promo == null) h::tap else null)
}

private class TapHandler(val fen: String) {
    private val input = MoveInput(fen)
    var selected by mutableStateOf<Int?>(null)
    var targets by mutableStateOf<Set<Int>>(emptySet())
    var promo by mutableStateOf<Pair<Int, Int>?>(null)
    var onMove: (String) -> Unit = {}
    var noMoves: () -> Unit = {}

    private fun clear() { selected = null; targets = emptySet() }
    fun tap(i: Int) {
        when (val r = input.tap(i)) {
            is TapResult.Selected -> { selected = r.from; targets = r.targets }
            is TapResult.Move -> { clear(); onMove(r.uci) }
            is TapResult.NeedsPromotion -> { clear(); promo = r.from to r.to }
            TapResult.Cleared -> {
                val own = Position.fromFen(fen).pieceAt(sqName(i))?.isUpperCase() == (fen.split(' ')[1] == "w")
                if (selected == null && own) noMoves()
                clear()
            }
        }
    }
}
