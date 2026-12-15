package com.abhinavxt.chessview.chess

val VALUE = mapOf('P' to 1, 'N' to 3, 'B' to 3, 'R' to 5, 'Q' to 9, 'K' to 0)

private fun value(p: Char) = VALUE.getValue(p.uppercaseChar())
private fun squares() = (0..63).map { sqName(it) }

fun material(pos: Position, white: Boolean): Int =
    squares().sumOf { sq -> pos.pieceAt(sq)?.takeIf { it.isUpperCase() == white }?.let(::value) ?: 0 }

/** A king can only capture an undefended piece, so as an attacker it counts as the most expensive one. */
private fun attackerValue(pos: Position, sq: String) = pos.pieceAt(sq)!!.let { if (it.uppercaseChar() == 'K') 100 else value(it) }

/** [sq] holds a non-king piece that is attacked and either undefended or attacked by something cheaper. */
fun isHanging(pos: Position, sq: String): Boolean {
    val p = pos.pieceAt(sq) ?: return false
    if (p.uppercaseChar() == 'K') return false
    val white = p.isUpperCase()
    val attackers = pos.attackersOf(sq, !white)
    if (attackers.isEmpty()) return false
    return pos.attackersOf(sq, white).isEmpty() || attackers.minOf { attackerValue(pos, it) } < value(p)
}

/**
 * Enemy squares hit by the piece that [uci] moves, when played from [pos]: the king, or a piece worth more than the
 * mover, or a hanging one. Empty unless the move is legal, the mover is not a king, and it cannot simply be taken.
 */
fun forkTargets(pos: Position, uci: String): List<String> {
    if (uci !in pos.legalMoves()) return emptyList()
    val next = pos.play(uci)
    val to = uci.substring(2, 4)
    val mover = next.pieceAt(to)!!
    if (mover.uppercaseChar() == 'K') return emptyList()
    // A checking forker is only safe if the check cannot be answered by taking it.
    if (isHanging(next, to) && (!next.isCheck() || next.legalMoves().any { it.substring(2, 4) == to })) return emptyList()
    val white = mover.isUpperCase()
    return squares().filter { sq ->
        val p = next.pieceAt(sq)
        p != null && p.isUpperCase() != white && to in next.attackersOf(sq, white) &&
            (p.uppercaseChar() == 'K' || value(p) > value(mover) || isHanging(next, sq))
    }.sortedBy { next.pieceAt(it)!!.uppercaseChar() != 'K' } // king first
}

/**
 * Change in (starter's material - opponent's material) after playing [moves] from [fen], at most [plies] of them.
 * A counted segment that ends on an opponent move (cut short or the natural end of the line) backs off one ply, so a
 * last capture that is not known to be answered is never counted. Null for an empty or illegal line.
 */
fun materialSwing(fen: String, moves: List<String>, plies: Int): Int? = try {
    var pos = Position.fromFen(fen)
    val white = pos.whiteToMove
    fun diff(p: Position) = material(p, white) - material(p, !white)
    var n = minOf(plies, moves.size)
    if (n % 2 == 0) n--
    if (n < 1) null else {
        val before = diff(pos)
        for (m in moves.take(n)) pos = pos.play(m)
        diff(pos) - before
    }
} catch (_: IllegalArgumentException) { null }
