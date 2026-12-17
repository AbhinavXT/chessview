package com.abhinavxt.chessview.data.puzzles

import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.chess.Threat
import com.abhinavxt.chessview.chess.ThreatKind
import com.abhinavxt.chessview.chess.forkTargets
import com.abhinavxt.chessview.chess.passTurn
import com.abhinavxt.chessview.chess.threats
import com.abhinavxt.chessview.data.analysis.Cause
import com.abhinavxt.chessview.data.analysis.NAMES
import com.abhinavxt.chessview.data.analysis.sanLine
import com.abhinavxt.chessview.data.database.LichessPuzzleEntity
import com.abhinavxt.chessview.data.database.PuzzleEntity

/**
 * One "spot their threat" position. The user taps a square involved in the opponent's threat; any of [answer] is right.
 * [move] is the threatening move in UCI (drawn as an arrow on reveal) and [reveal] says it in words.
 */
data class ThreatItem(val fen: String, val flipped: Boolean, val prompt: String, val answer: Set<String>, val move: String, val reveal: String, val own: Boolean = false)

private val OWN_CAUSES = setOf(Cause.IGNORED_THREAT.name, Cause.LAST_MOVE_BLINDNESS.name)

private fun Position.name(sq: String) = pieceAt(sq)?.let { NAMES[it.uppercaseChar()] } ?: "piece"
private fun squaresOf(uci: String) = setOf(uci.substring(0, 2), uci.substring(2, 4))

/** A position from one of the user's own puzzles where they ignored a threat; null for other causes or when [threats] finds none. */
fun ownThreatItem(p: PuzzleEntity): ThreatItem? {
    if (p.cause !in OWN_CAUSES) return null
    return try {
        val all = threats(p.fen)
        val t = all.firstOrNull() ?: return null
        val victim = Position.fromFen(passTurn(p.fen)) // our pieces, as the threat sees them
        val san = sanLine(victim.fen, listOf(t.uci))
        ThreatItem(
            fen = p.fen, flipped = !Position.fromFen(p.fen).whiteToMove,
            prompt = "Your move. What is your opponent threatening? Tap a square involved.",
            answer = all.flatMapTo(LinkedHashSet()) { squaresOf(it.uci) + it.targets },
            move = t.uci, reveal = "Your opponent threatens $san, ${describe(victim, t)}.", own = true,
        )
    } catch (_: RuntimeException) { null }
}

private fun describe(victim: Position, t: Threat) = when (t.kind) {
    ThreatKind.MATE -> "checkmate"
    ThreatKind.WIN_PIECE -> "winning your ${victim.name(t.targets[0])} on ${t.targets[0]}"
    ThreatKind.FORK -> "a fork of your " + t.targets.joinToString(" and your ") { victim.name(it) }
}

/** The position after the puzzle's first move, seen by the side that just moved; the threat is the solver's reply. Null for a malformed line. */
fun lichessThreatItem(p: LichessPuzzleEntity): ThreatItem? {
    val m = p.moves.split(' ').filter { it.length >= 4 }
    if (m.size < 2) return null
    return try {
        val start = Position.fromFen(p.fen)
        val pos = start.play(m[0])
        val reply = m[1]
        val san = pos.uciToSan(reply)
        val after = pos.play(reply)
        val forks = forkTargets(pos, reply)
        val capture = pos.pieceAt(reply.substring(2, 4)) != null
        if (!capture && forks.isEmpty() && !after.isCheck()) return null // a quiet move has no concrete square to tap
        val how = when {
            after.isCheck() && after.legalMoves().isEmpty() -> "checkmate"
            forks.isNotEmpty() -> "a fork of your " + forks.joinToString(" and your ") { after.name(it) }
            capture -> "winning your ${pos.name(reply.substring(2, 4))} on ${reply.substring(2, 4)}"
            else -> "giving check"
        }
        ThreatItem(
            fen = pos.fen, flipped = !start.whiteToMove, // the viewer is the side that moved first
            prompt = "Your opponent is to move. What do they win? Tap a square involved.",
            answer = squaresOf(reply) + forks, move = reply, reveal = "Your opponent threatens $san, $how.",
        )
    } catch (_: RuntimeException) { null }
}

/** Squares are named like "e4". The caller keeps only the first tap. */
fun judgeThreatTap(item: ThreatItem, sq: String) = sq in item.answer
