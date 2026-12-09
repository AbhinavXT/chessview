package com.abhinavxt.chessview.chess

import com.abhinavxt.chessview.data.insights.PgnParser

const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

data class Ply(val index: Int, val fenBefore: String, val uci: String, val san: String, val fenAfter: String)

/** Plays [sans] from [initialFen]; throws IllegalArgumentException naming the failing ply index. */
fun replay(initialFen: String, sans: List<String>): List<Ply> {
    var pos = Position.fromFen(initialFen)
    return sans.mapIndexed { i, san ->
        try {
            val uci = pos.sanToUci(san)
            val next = pos.play(uci)
            Ply(i, pos.fen, uci, pos.uciToSan(uci), next.fen).also { pos = next }
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("Replay failed at ply $i ($san): ${e.message}", e)
        }
    }
}

/** Replays a game's PGN; honours a FEN header when present. */
fun replayPgn(pgn: String): List<Ply> {
    val parsed = PgnParser.parse(pgn)
    return replay(parsed.headers["FEN"] ?: START_FEN, parsed.sanMoves)
}
