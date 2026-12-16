package com.abhinavxt.chessview.ui.screens.review

import com.abhinavxt.chessview.data.analysis.Classification
import com.abhinavxt.chessview.data.analysis.GameSummary
import com.abhinavxt.chessview.engine.SearchLimits
import com.abhinavxt.chessview.ui.components.evalText
import kotlin.math.roundToInt

enum class ArrowKind { Best, Played }

/**
 * Board arrows: after an inaccuracy, mistake or blunder, the move [played] (red) and the [prevBest] move that was
 * better (green), both from the position before it; otherwise the engine's [best] move here (green).
 */
internal fun arrowsFor(played: String?, prevBest: String?, best: String?, lastClass: Classification?): List<Pair<String, ArrowKind>> {
    fun String?.ok() = this?.takeIf { it.length >= 4 }
    val flagged = lastClass == Classification.INACCURACY || lastClass == Classification.MISTAKE || lastClass == Classification.BLUNDER
    if (flagged && played.ok() != null) return listOfNotNull(played.ok()?.let { it to ArrowKind.Played }, prevBest.ok()?.let { it to ArrowKind.Best })
    return listOfNotNull(best.ok()?.let { it to ArrowKind.Best })
}

/** Plies searched in the current run: stored rows still without a classification (a finished game has them all; the last position never has one). */
internal fun runProgress(rows: List<com.abhinavxt.chessview.data.database.PlyAnalysisEntity>, plyCount: Int): Int =
    rows.count { it.classification == null && it.ply < plyCount }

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

/** "−1.0 → +1.5": the score before and after a move, both from White's point of view like the eval bar and lines. */
internal fun scoreChangeText(beforeCp: Int?, beforeMate: Int?, afterCp: Int?, afterMate: Int?, whiteMoved: Boolean): String =
    "${evalText(beforeCp, beforeMate, true, whiteMoved)} → ${evalText(afterCp, afterMate, true, !whiteMoved)}"

/** Time estimate for analysing [positions] ("under a minute", "about 3 min") from the per-position budget of each mode. */
internal fun analysisEstimate(positions: Int, deep: Boolean): String {
    val seconds = positions * (if (deep) 4.0 else 0.7)
    return if (seconds < 60) "under a minute" else "about ${(seconds / 60).roundToInt()} min"
}
