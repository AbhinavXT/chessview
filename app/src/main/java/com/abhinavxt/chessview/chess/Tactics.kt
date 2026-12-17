package com.abhinavxt.chessview.chess

val VALUE = mapOf('P' to 1, 'N' to 3, 'B' to 3, 'R' to 5, 'Q' to 9, 'K' to 0)

private fun value(p: Char) = VALUE.getValue(p.uppercaseChar())
private fun squares() = (0..63).map { sqName(it) }

fun material(pos: Position, white: Boolean): Int =
    squares().sumOf { sq -> pos.pieceAt(sq)?.takeIf { it.isUpperCase() == white }?.let(::value) ?: 0 }

/** A king can only capture an undefended piece, so as an attacker it counts as the most expensive one. */
private fun attackerValue(pos: Position, sq: String) = pos.pieceAt(sq)!!.let { if (it.uppercaseChar() == 'K') 100 else value(it) }

/**
 * [pinned] cannot leave the line between [target] and [pinner] (inclusive of the pinner) without exposing the king.
 * For a relative pin [target] is the square of the queen instead: the piece may legally move, but it costs the queen.
 */
data class Pin(val pinned: String, val pinner: String, val target: String)

private val RAYS = listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1, -1 to 0, 1 to 0, 0 to -1, 0 to 1)

/** Absolute pins against [white]'s king: one own piece between the king and an enemy bishop, rook or queen that x-rays it. */
fun absolutePins(pos: Position, white: Boolean): List<Pin> = squares()
    .filter { pos.pieceAt(it) == if (white) 'K' else 'k' }.flatMap { pinsTo(pos, white, it, "BQ", "RQ") }

/**
 * Relative pins against [white]'s queen: a non-queen piece between the queen and an enemy bishop or rook that x-rays it.
 * A queen pinner is excluded (it would be worth as much as the target), as is a pinned queen. Pawns are included.
 */
fun relativePins(pos: Position, white: Boolean): List<Pin> = squares()
    .filter { pos.pieceAt(it) == if (white) 'Q' else 'q' }.flatMap { pinsTo(pos, white, it, "B", "R") }
    .filter { pos.pieceAt(it.pinned)!!.uppercaseChar() != 'K' && value(pos.pieceAt(it.pinned)!!) < 9 }

private fun pinsTo(pos: Position, white: Boolean, target: String, diagonal: String, straight: String): List<Pin> {
    val out = ArrayList<Pin>()
    for ((dr, dc) in RAYS) {
        val kinds = if (dr != 0 && dc != 0) diagonal else straight
        var mine: String? = null
        var c = target[0] + dc; var r = target[1] + dr * -1 // rank grows upwards, dr is in board rows
        while (c in 'a'..'h' && r in '1'..'8') {
            val sq = "$c$r"
            val p = pos.pieceAt(sq)
            if (p != null) {
                if (p.isUpperCase() == white) { if (mine != null) break; mine = sq }
                else { if (mine != null && p.uppercaseChar() in kinds) out.add(Pin(mine, sq, target)); break }
            }
            c += dc; r += dr * -1
        }
    }
    return out
}

private fun onPinLine(pin: Pin, sq: String): Boolean {
    val (kf, kr) = pin.target[0] to pin.target[1]
    val (pf, pr) = pin.pinner[0] to pin.pinner[1]
    val df = (pf - kf).coerceIn(-1, 1); val dr = (pr - kr).coerceIn(-1, 1)
    var c = kf + df; var r = kr + dr
    while (true) { if ("$c$r" == sq) return true; if ("$c$r" == pin.pinner) return false; c += df; r += dr }
}

/** [Position.attackersOf] minus pieces that are absolutely pinned and could not legally capture on [sq]. */
private fun legalAttackers(pos: Position, sq: String, byWhite: Boolean): List<String> {
    val pins = absolutePins(pos, byWhite)
    return pos.attackersOf(sq, byWhite).filter { a -> pins.none { it.pinned == a && !onPinLine(it, sq) } }
}

/** [sq] holds a non-king piece that is attacked and either undefended or attacked by something cheaper. Pinned pieces neither capture nor defend. */
fun isHanging(pos: Position, sq: String): Boolean {
    val p = pos.pieceAt(sq) ?: return false
    if (p.uppercaseChar() == 'K') return false
    val white = p.isUpperCase()
    val attackers = legalAttackers(pos, sq, !white)
    if (attackers.isEmpty()) return false
    return legalAttackers(pos, sq, white).isEmpty() || attackers.minOf { attackerValue(pos, it) } < value(p)
}

/** Enemy pieces (worth at least a knight) that [uci] newly pins to their king with the moved piece, or empty. */
fun newPins(pos: Position, uci: String): List<Pin> = newPinsBy(pos, uci, ::absolutePins)

/** Like [newPins] but pins to the enemy queen (see [relativePins]). */
fun newQueenPins(pos: Position, uci: String): List<Pin> = newPinsBy(pos, uci, ::relativePins)

private fun newPinsBy(pos: Position, uci: String, pinsOf: (Position, Boolean) -> List<Pin>): List<Pin> {
    if (uci !in pos.legalMoves()) return emptyList()
    val next = pos.play(uci)
    val to = uci.substring(2, 4)
    if (isHanging(next, to) || next.isCheck()) return emptyList() // a check must be answered, so nothing is pinned in practice
    val old = pinsOf(pos, !pos.whiteToMove).map { it.pinned }
    return pinsOf(next, !pos.whiteToMove).filter { it.pinner == to && it.pinned !in old && value(next.pieceAt(it.pinned)!!) >= 3 }
}

/**
 * Enemy squares hit by the piece that [uci] moves, when played from [pos]: the king, or a piece worth more than the
 * mover, or a hanging one. Empty unless the move is legal, the mover is not a king, and it cannot simply be taken.
 */
fun forkTargets(pos: Position, uci: String): List<String> = if (uci in pos.legalMoves()) forkTargetsOfLegal(pos, uci) else emptyList()

private fun forkTargetsOfLegal(pos: Position, uci: String): List<String> {
    val next = pos.play(uci)
    val to = uci.substring(2, 4)
    val mover = next.pieceAt(to)!!
    if (mover.uppercaseChar() == 'K') return emptyList()
    // A checking forker is only safe if the check cannot be answered by taking it.
    if (isHanging(next, to) && (!next.isCheck() || next.legalMoves().any { it.substring(2, 4) == to })) return emptyList()
    val white = mover.isUpperCase()
    return squares().filter { sq ->
        val p = next.pieceAt(sq)
        p != null && p.isUpperCase() != white && to in legalAttackers(next, sq, white) &&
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

/**
 * Pieces (uppercase letters) captured in the same counted segment as [materialSwing]: first what the starter lost,
 * then what the starter took. Empty lists for an empty or illegal line.
 */
fun capturedBy(fen: String, moves: List<String>, plies: Int): Pair<List<Char>, List<Char>> = try {
    var pos = Position.fromFen(fen)
    var n = minOf(plies, moves.size)
    if (n % 2 == 0) n--
    val lost = ArrayList<Char>(); val took = ArrayList<Char>()
    for ((i, m) in moves.take(maxOf(n, 0)).withIndex()) {
        require(m in pos.legalMoves())
        val enPassant = pos.pieceAt(m.substring(0, 2))?.uppercaseChar() == 'P' && m[0] != m[2] && pos.pieceAt(m.substring(2, 4)) == null
        (pos.pieceAt(m.substring(2, 4))?.uppercaseChar() ?: if (enPassant) 'P' else null)?.let { (if (i % 2 == 0) took else lost) += it }
        pos = pos.play(m)
    }
    lost to took
} catch (_: IllegalArgumentException) { emptyList<Char>() to emptyList() }

enum class ThreatKind { MATE, WIN_PIECE, FORK }

/** A move the opponent would play if it were their turn: [targets] are our squares it wins or hits (empty for mate). */
data class Threat(val uci: String, val kind: ThreatKind, val targets: List<String>)

/** [fen] with the other side to move and no en passant square. */
fun passTurn(fen: String): String =
    fen.split(' ').toMutableList().also { it[1] = if (it[1] == "w") "b" else "w"; if (it.size > 3) it[3] = "-" }.joinToString(" ")

/**
 * What the side NOT to move in [fen] threatens: mate in one, taking a hanging piece worth a minor or more, or a fork
 * that hits the king or a minor piece or better. Empty when the side to move is in check.
 * shortcut: no SEE, only [isHanging]; upgrade if the tags look wrong on real games.
 */
fun threats(fen: String): List<Threat> {
    if (Position.fromFen(fen).isCheck()) return emptyList()
    val pos = Position.fromFen(passTurn(fen))
    return pos.legalMoves().mapNotNull { m ->
        val to = m.substring(2, 4)
        val next = pos.play(m)
        val taken = pos.pieceAt(to)
        val forks = forkTargetsOfLegal(pos, m) // m is from legalMoves(), so skip the legality re-check
        when {
            next.isCheck() && next.legalMoves().isEmpty() -> Threat(m, ThreatKind.MATE, emptyList())
            taken != null && value(taken) >= 3 && isHanging(pos, to) -> Threat(m, ThreatKind.WIN_PIECE, listOf(to))
            forks.size >= 2 && forks.any { pos.pieceAt(it)!!.uppercaseChar() == 'K' || value(pos.pieceAt(it)!!) >= 3 } ->
                Threat(m, ThreatKind.FORK, forks)
            else -> null
        }
    }
}

/** [white]'s pieces worth a minor or more: [hanging] ones see [isHanging]; [loose] ones are not hanging but have no defender. */
data class Loose(val hanging: List<String>, val loose: List<String>)

fun looseSquares(pos: Position, white: Boolean): Loose {
    val mine = squares().filter { sq -> pos.pieceAt(sq)?.let { it.isUpperCase() == white && value(it) >= 3 } == true }
    val hanging = mine.filter { isHanging(pos, it) }
    return Loose(hanging, (mine - hanging.toSet()).filter { legalAttackers(pos, it, white).isEmpty() })
}
