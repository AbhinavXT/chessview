package com.abhinavxt.chessview.data.analysis

import kotlin.math.exp

enum class Classification { BEST, GOOD, INACCURACY, MISTAKE, BLUNDER }

/** Drop in the mover's win probability, in win% points. The only place thresholds live. */
object Thresholds {
    const val INACCURACY = 5.0
    const val MISTAKE = 10.0
    const val BLUNDER = 15.0
}

/** White's win% (0..100) from a White-POV eval. Lichess formula, cp clamped to +-1000. Mate wins outright. */
fun winPercent(cp: Int?, mate: Int?, whiteToMove: Boolean): Double = when {
    // mate == 0 means the side to move is mated
    mate == 0 -> if (whiteToMove) 0.0 else 100.0
    mate != null -> if (mate > 0) 100.0 else 0.0
    cp != null -> 50 + 50 * (2 / (1 + exp(-0.00368208 * cp.coerceIn(-1000, 1000))) - 1)
    else -> error("eval has neither cp nor mate")
}

/** Mover's win% lost by the move; both arguments are White win%. */
fun winDrop(whiteWinBefore: Double, whiteWinAfter: Double, moverIsWhite: Boolean): Double =
    if (moverIsWhite) whiteWinBefore - whiteWinAfter else whiteWinAfter - whiteWinBefore

/** [givesMate]: the move checkmates, which is always best whatever the engine's preferred mate or the win% rounding. */
fun classify(move: String, bestMove: String?, drop: Double, givesMate: Boolean = false): Classification = when {
    givesMate || move == bestMove -> Classification.BEST
    drop >= Thresholds.BLUNDER -> Classification.BLUNDER
    drop >= Thresholds.MISTAKE -> Classification.MISTAKE
    drop >= Thresholds.INACCURACY -> Classification.INACCURACY
    else -> Classification.GOOD
}

/** Puzzle selection and answer checking, in mover win% points. */
object PuzzleRules {
    const val MIN_WIN_BEFORE = 10.0 // skip positions already lost
    const val ACCEPT = Thresholds.INACCURACY // a move this close to the best line counts as solved
    const val LINES = 3 // MultiPV width at generation
    const val MAX_ACCEPTED = 2 // more accepted lines than this = no single idea to find; skip
}
