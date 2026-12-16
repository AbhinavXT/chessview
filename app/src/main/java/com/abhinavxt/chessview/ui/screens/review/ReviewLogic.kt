package com.abhinavxt.chessview.ui.screens.review

import com.abhinavxt.chessview.data.analysis.Classification
import com.abhinavxt.chessview.data.analysis.GameSummary
import com.abhinavxt.chessview.data.analysis.isFlaw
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
    val flagged = lastClass?.isFlaw == true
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

/** Board plies (move index + 1, so the position after the move) of [white]'s moves rated [cls]; [classes] is indexed by move. */
private fun plies(classes: List<Classification?>, white: Boolean, cls: Classification) =
    classes.indices.filter { classes[it] == cls && (it % 2 == 0) == white }.map { it + 1 }

/** The first [white] move rated [cls] after board ply [cur], wrapping to the first; null when there is none. */
internal fun nextOfClass(classes: List<Classification?>, white: Boolean, cls: Classification, cur: Int): Int? =
    plies(classes, white, cls).let { p -> p.firstOrNull { it > cur } ?: p.firstOrNull() }

/** (position, total) of board ply [ply] among that player's moves of its class, 1-based; null when [ply] is not such a move. */
internal fun indexInClass(classes: List<Classification?>, white: Boolean, cls: Classification, ply: Int): Pair<Int, Int>? =
    plies(classes, white, cls).let { p -> p.indexOf(ply).takeIf { it >= 0 }?.let { it + 1 to p.size } }

enum class KeyFilter { Me, Opponent, Both }

private val KEY_CLASSES = setOf(Classification.BRILLIANT, Classification.GREAT, Classification.MISS, Classification.MISTAKE, Classification.BLUNDER)

/** Board plies worth stopping at: key classes of the filtered side(s) plus the [bookExit] ply, in order. */
internal fun keyMoments(classes: List<Classification?>, mySideWhite: Boolean, filter: KeyFilter, bookExit: Int?): List<Int> =
    (classes.indices.filter { i ->
        classes[i] in KEY_CLASSES && when (filter) {
            KeyFilter.Both -> true
            KeyFilter.Me -> (i % 2 == 0) == mySideWhite
            KeyFilter.Opponent -> (i % 2 == 0) != mySideWhite
        }
    }.map { it + 1 } + listOfNotNull(bookExit)).distinct().sorted()

/** The key moment after ([dir] > 0) or before the board ply [cur]; null at the ends. */
internal fun nextKey(list: List<Int>, cur: Int, dir: Int): Int? = if (dir > 0) list.firstOrNull { it > cur } else list.lastOrNull { it < cur }

/** "Blunder", "Miss": a classification's singular name. */
internal fun className(c: Classification) = c.name.lowercase().replaceFirstChar { it.uppercase() }

/** "Book until 6… Nf6 · Sicilian Defense: Najdorf Variation · your 12th game in this opening"; [exitPly] is the board ply after the last book move. */
internal fun bookLine(exitPly: Int, san: String, name: String?, games: Int): String =
    "Book until ${moveLabel(exitPly - 1, san)}" + (name?.let { " · $it" } ?: "") +
        if (name != null && games > 0) " · your ${com.abhinavxt.chessview.data.analysis.ordinal(games)} game in this opening" else ""
