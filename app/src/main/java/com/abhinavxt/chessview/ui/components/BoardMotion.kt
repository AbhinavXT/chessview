package com.abhinavxt.chessview.ui.components

import com.abhinavxt.chessview.chess.Position

/** One piece travelling between squares (0 = a8, row-major); [piece] is the FEN letter it shows at the start, [end] at the finish (differs on promotion). */
internal data class Slide(val from: Int, val to: Int, val piece: Char, val end: Char = piece)

/** What a single move looks like on the board: pieces that slide (two for castling) and the captured piece, which fades out (or in when [reversed]). */
internal data class MoveMotion(val slides: List<Slide>, val captured: Pair<Int, Char>?, val reversed: Boolean = false)

/** The move that turns [oldFen] into [newFen] (or the undo of one), or null when they are not exactly one legal move apart (jumps, same position). */
internal fun detectMotion(oldFen: String, newFen: String): MoveMotion? = forwardMotion(oldFen, newFen)
    ?: forwardMotion(newFen, oldFen)?.let { m ->
        MoveMotion(m.slides.map { Slide(it.to, it.from, it.end, it.piece) }, m.captured, reversed = true)
    }

private fun forwardMotion(oldFen: String, newFen: String): MoveMotion? = try {
    val old = Position.fromFen(oldFen)
    val target = newFen.substringBefore(' ')
    val targetKey = moveKey(newFen)
    if (oldFen.substringBefore(' ') == target) null else {
        val cells = parsePlacement(oldFen)
        old.legalMoveObjs().firstOrNull { moveKey(old.apply(it).fen) == targetKey }?.let { m ->
            val piece = cells[m.from]!!
            val ep = piece.lowercaseChar() == 'p' && cells[m.to] == null && m.from % 8 != m.to % 8
            val capSq = if (ep) m.from / 8 * 8 + m.to % 8 else m.to
            val end = m.promo?.let { if (piece.isUpperCase()) it.uppercaseChar() else it.lowercaseChar() } ?: piece
            val slides = mutableListOf(Slide(m.from, m.to, piece, end))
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

/** Placement, side to move and move number: matching all three rules out multi-ply jumps that happen to reach the same placement. */
private fun moveKey(fen: String): List<String?> = fen.split(' ').let { listOf(it.getOrNull(0), it.getOrNull(1), it.getOrNull(5)) }
