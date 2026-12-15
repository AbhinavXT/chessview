package com.abhinavxt.chessview.ui.components

import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.chess.sqIndex

sealed interface TapResult {
    data class Selected(val from: Int, val targets: Set<Int>) : TapResult
    data class Move(val uci: String) : TapResult
    data class NeedsPromotion(val from: Int, val to: Int) : TapResult
    data object Cleared : TapResult
}

/** Tap-to-move state machine for one position. Squares are 0 = a8, row-major. Castling is the king moving two squares. */
class MoveInput(fen: String) {
    private val legal: List<Triple<Int, Int, String>> = Position.fromFen(fen).legalMoves()
        .map { Triple(sqIndex(it.substring(0, 2)), sqIndex(it.substring(2, 4)), it) }
    private var selected: Int? = null

    fun tap(idx: Int): TapResult {
        selected?.let { from ->
            if (from == idx) { selected = null; return TapResult.Cleared }
            val hits = legal.filter { it.first == from && it.second == idx }
            if (hits.size > 1) { selected = null; return TapResult.NeedsPromotion(from, idx) } // one hit per promotion piece
            hits.firstOrNull()?.let { selected = null; return TapResult.Move(it.third) }
        }
        val targets = legal.filter { it.first == idx }.mapTo(HashSet()) { it.second }
        if (targets.isEmpty()) { selected = null; return TapResult.Cleared }
        selected = idx
        return TapResult.Selected(idx, targets)
    }
}

/** Screen cell (row from top, col from left) to square index, honouring board flip. */
internal fun squareAt(row: Int, col: Int, flipped: Boolean): Int =
    if (flipped) (7 - row) * 8 + (7 - col) else row * 8 + col

/** Tap position in pixels to square index, or null if outside the board. */
internal fun squareAtOffset(x: Float, y: Float, boardSize: Float, flipped: Boolean): Int? {
    val sq = boardSize / 8f
    val col = (x / sq).toInt()
    val row = (y / sq).toInt()
    if (x < 0f || y < 0f || col !in 0..7 || row !in 0..7) return null
    return squareAt(row, col, flipped)
}
