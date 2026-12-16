package com.abhinavxt.chessview.ui.components

import com.abhinavxt.chessview.chess.Position

/** One piece travelling between squares (0 = a8, row-major); [piece] is the FEN letter it has before the move. */
internal data class Slide(val from: Int, val to: Int, val piece: Char)

/** What a single move looks like on the board: pieces that slide (two for castling) and the piece that disappears, if any. */
internal data class MoveMotion(val slides: List<Slide>, val captured: Pair<Int, Char>?)

/** The move that turns [oldFen] into [newFen], or null when they are not exactly one legal move apart (jumps, same position). */
internal fun detectMotion(oldFen: String, newFen: String): MoveMotion? = try {
    val old = Position.fromFen(oldFen)
    val target = newFen.substringBefore(' ')
    if (oldFen.substringBefore(' ') == target) null else {
        val cells = parsePlacement(oldFen)
        old.legalMoveObjs().firstOrNull { old.apply(it).fen.substringBefore(' ') == target }?.let { m ->
            val piece = cells[m.from]!!
            val ep = piece.lowercaseChar() == 'p' && cells[m.to] == null && m.from % 8 != m.to % 8
            val capSq = if (ep) m.from / 8 * 8 + m.to % 8 else m.to
            val slides = mutableListOf(Slide(m.from, m.to, piece))
            if (piece.lowercaseChar() == 'k' && kotlin.math.abs(m.to - m.from) == 2) {
                val rf = if (m.to > m.from) m.from + 3 else m.from - 4
                slides += Slide(rf, if (m.to > m.from) m.from + 1 else m.from - 1, cells[rf]!!)
            }
            MoveMotion(slides, cells[capSq]?.let { capSq to it })
        }
    }
} catch (_: Exception) {
    null
}

/** Square of the king of the side to move when it is in check, else null (also null for unreadable FENs). */
internal fun checkedKingSquare(fen: String): Int? = try {
    val pos = Position.fromFen(fen)
    if (pos.isCheck()) parsePlacement(fen).indexOf(if (pos.whiteToMove) 'K' else 'k').takeIf { it >= 0 } else null
} catch (_: Exception) {
    null
}
