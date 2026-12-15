package com.abhinavxt.chessview.data.puzzles

import com.abhinavxt.chessview.chess.Position

sealed interface LineStep {
    /** Correct; [reply] is the opponent move to auto-play. */
    data class Continue(val reply: String) : LineStep
    data object Solved : LineStep
    data object Wrong : LineStep
}

/** Position shown to the solver: the puzzle FEN after the opponent's first move. */
fun startFen(fen: String, firstMove: String): String = Position.fromFen(fen).play(firstMove).fen

/**
 * Judges [uci] played in [fenBefore] as the solver's move number [i] (index into [expected], the full Lichess
 * move list). The listed move is right; so is any checkmate, since the game ends there.
 */
fun step(fenBefore: String, expected: List<String>, i: Int, uci: String): LineStep {
    val mates = uci != expected[i] && Position.fromFen(fenBefore).let { p ->
        p.legalMoves().contains(uci) && p.play(uci).let { it.isCheck() && it.legalMoves().isEmpty() }
    }
    return when {
        uci != expected[i] && !mates -> LineStep.Wrong
        mates || i == expected.lastIndex -> LineStep.Solved
        else -> LineStep.Continue(expected[i + 1])
    }
}
