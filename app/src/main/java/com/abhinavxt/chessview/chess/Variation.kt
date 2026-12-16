package com.abhinavxt.chessview.chess

enum class LineSource { USER, ENGINE_BEST, ENGINE_REFUTATION, ENGINE_PV }

const val MAX_ENGINE_PLIES = 10

/**
 * A single side line from main-line position [basePly]. [idx]: -1 = the base position, 0..ucis.lastIndex = after that move.
 * No nesting: a move inside a variation truncates it and continues.
 */
data class Variation(val basePly: Int, val ucis: List<String>, val idx: Int, val source: LineSource) {
    /** FEN after each move; stops at the first illegal move. */
    fun fens(baseFen: String): List<String> = walk(baseFen).map { it.second }

    /** SAN of each move; stops at the first illegal move. */
    fun sans(baseFen: String): List<String> = walk(baseFen).map { it.first }

    /** Playing the next move of the line just steps; any other move drops the rest and appends. A user move makes it a USER line. */
    fun play(uci: String, baseFen: String): Variation {
        val cur = if (idx < 0) baseFen else fens(baseFen).getOrNull(idx) ?: return this
        if (uci !in Position.fromFen(cur).legalMoves()) return this // illegal (e.g. missing promotion letter): unchanged
        return if (ucis.getOrNull(idx + 1) == uci) copy(idx = idx + 1)
        else Variation(basePly, ucis.take(idx + 1) + uci, idx + 1, LineSource.USER)
    }

    fun step(d: Int): Variation = copy(idx = (idx + d).coerceIn(-1, ucis.lastIndex))

    private fun walk(baseFen: String): List<Pair<String, String>> {
        var pos = Position.fromFen(baseFen)
        val out = ArrayList<Pair<String, String>>()
        for (u in ucis) {
            val san = try { pos.uciToSan(u) } catch (_: IllegalArgumentException) { break }
            pos = pos.play(u)
            out.add(san to pos.fen)
        }
        return out
    }
}

/** Engine line as a variation: the legal prefix of [pv], at most [MAX_ENGINE_PLIES], at idx 0. Null when the first move is illegal. */
fun engineVariation(basePly: Int, baseFen: String, pv: List<String>, src: LineSource): Variation? {
    val v = Variation(basePly, pv.take(MAX_ENGINE_PLIES), 0, src)
    val n = v.fens(baseFen).size
    return if (n == 0) null else v.copy(ucis = v.ucis.take(n))
}

/**
 * Result of a move on the board while at main-line ply [cur] (or inside [v]): (new main-line ply, null) when it
 * follows the game, else (null, the variation).
 */
fun mainlineOrVariation(plies: List<Ply>, cur: Int, v: Variation?, uci: String): Pair<Int?, Variation?> {
    fun fenAt(i: Int) = plies.getOrNull(i)?.fenBefore ?: plies.lastOrNull()?.fenAfter ?: START_FEN
    return when {
        v != null -> null to v.play(uci, fenAt(v.basePly))
        plies.getOrNull(cur)?.uci == uci -> (cur + 1) to null
        uci !in Position.fromFen(fenAt(cur)).legalMoves() -> cur to null // illegal: stay put
        else -> null to Variation(cur, listOf(uci), 0, LineSource.USER)
    }
}
