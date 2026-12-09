package com.abhinavxt.chessview.chess

import com.abhinavxt.chessview.data.insights.PgnParser

const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

data class Ply(val index: Int, val fenBefore: String, val uci: String, val san: String, val fenAfter: String)

/** Plays [sans] from [initialFen]; throws IllegalArgumentException naming the failing ply index. */
fun replay(initialFen: String, sans: List<String>): List<Ply> {
    var pos = Position.fromFen(initialFen)
    return sans.mapIndexed { i, san ->
        try {
            val legal = pos.legalMoveObjs()
            val m = pos.parseSan(san, legal)
            val next = pos.apply(m)
            Ply(i, pos.fen, m.uci, pos.sanOf(m, legal), next.fen).also { pos = next }
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("Replay failed at ply $i ($san): ${e.message}", e)
        }
    }
}

/** Like [replayPgn] but returns null for a game that cannot be replayed, so bulk runs carry on. */
fun replayOrNull(pgn: String): List<Ply>? = try { replayPgn(pgn) } catch (_: IllegalArgumentException) { null }

/** Replays a game's PGN; honours a FEN header when present. Throws IllegalArgumentException on bad FEN or an illegal/ambiguous move. */
fun replayPgn(pgn: String): List<Ply> {
    val parsed = PgnParser.parse(pgn)
    return replay(parsed.headers["FEN"] ?: START_FEN, parsed.sanMoves)
}
