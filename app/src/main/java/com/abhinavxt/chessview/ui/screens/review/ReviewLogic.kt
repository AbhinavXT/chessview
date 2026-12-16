package com.abhinavxt.chessview.ui.screens.review

import com.abhinavxt.chessview.data.analysis.Classification
import com.abhinavxt.chessview.data.analysis.GameSummary
import com.abhinavxt.chessview.engine.SearchLimits

enum class ArrowKind { Best, Threat }

/**
 * The board arrow for the position after [lastMove] (null at the start): the engine's best move here, green normally
 * and red when the move just played was a mistake or blunder (the arrow is then the punishment).
 */
internal fun arrowFor(bestMove: String?, lastClass: Classification?): Pair<String, ArrowKind>? {
    val uci = bestMove?.takeIf { it.length >= 4 } ?: return null
    val bad = lastClass == Classification.MISTAKE || lastClass == Classification.BLUNDER
    return uci to if (bad) ArrowKind.Threat else ArrowKind.Best
}

/** (classification, White count, Black count) rows of the summary table, best first. */
internal fun countRows(s: GameSummary): List<Triple<Classification, Int, Int>> =
    Classification.entries.map { c -> Triple(c, s.white.counts[c] ?: 0, s.black.counts[c] ?: 0) }

/** "Deep" when most stored searches reached the deep depth, else "Quick"; depth is the median reached depth. */
internal fun analysisMode(depths: List<Int>): Pair<String, Int>? {
    if (depths.isEmpty()) return null
    val median = depths.sorted()[depths.size / 2]
    return (if (median >= SearchLimits.DEEP.depth - 1) "Deep" else "Quick") to median
}

/** "12. Qxb7" for White's move, "12… Qxb7" for Black's; [index] is the 0-based move index. */
internal fun moveLabel(index: Int, san: String) = "${index / 2 + 1}${if (index % 2 == 0) "." else "…"} $san"
