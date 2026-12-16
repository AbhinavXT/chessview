package com.abhinavxt.chessview.ui.components

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
    val move by rememberUpdatedState(onMove)
    val input = remember(fen) { MoveInput(fen) }
    var selected by remember(fen) { mutableStateOf<Int?>(null) }
    var targets by remember(fen) { mutableStateOf<Set<Int>>(emptySet()) }
    var promo by remember(fen) { mutableStateOf<Pair<Int, Int>?>(null) }

    fun clear() { selected = null; targets = emptySet() }
    fun tap(i: Int) {
        when (val r = input.tap(i)) {
            is TapResult.Selected -> { selected = r.from; targets = r.targets }
            is TapResult.Move -> { clear(); move(r.uci) }
            is TapResult.NeedsPromotion -> { clear(); promo = r.from to r.to }
            TapResult.Cleared -> {
                val own = Position.fromFen(fen).let { p -> p.pieceAt(sqName(i))?.isUpperCase() == fen.split(' ')[1].equals("w") }
                if (selected == null && own) Toast.makeText(context, "No legal moves for that piece", Toast.LENGTH_SHORT).show()
                clear()
            }
        }
    }
    promo?.let { (f, t) -> PromotionPicker(f, t, { promo = null; move(it) }, { promo = null }) }
    return BoardInputState(selected, targets, if (enabled && promo == null) ::tap else null)
}
