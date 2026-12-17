package com.abhinavxt.chessview.ui.screens.review

import com.abhinavxt.chessview.chess.LineSource
import com.abhinavxt.chessview.chess.MAX_ENGINE_PLIES
import com.abhinavxt.chessview.chess.Ply
import com.abhinavxt.chessview.chess.START_FEN
import com.abhinavxt.chessview.chess.Variation
import com.abhinavxt.chessview.chess.mainlineOrVariation
import com.abhinavxt.chessview.data.analysis.RetryVerdict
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

internal val RETRYABLE = setOf(Classification.MISTAKE, Classification.BLUNDER, Classification.MISS)

/** True when move [i] was played by me (White moves are even indices) and is a mistake, miss or blunder. */
internal fun isMyRetryable(i: Int, iAmWhite: Boolean, c: Classification?): Boolean = (i % 2 == 0) == iAmWhite && c in RETRYABLE

/** First position index in [from, to) holding one of my flawed moves I have not yet guessed; null if none. */
internal fun guessStop(from: Int, to: Int, mineFlaw: (Int) -> Boolean, guessed: Set<Int>): Int? = (from until to).firstOrNull { mineFlaw(it) && it !in guessed }

/** "Blunder", "Miss": a classification's singular name. */
internal fun className(c: Classification) = c.name.lowercase().replaceFirstChar { it.uppercase() }

/** "Book until 6… Nf6 · Sicilian Defense: Najdorf Variation · your 12th game in this opening"; [exitPly] is the board ply after the last book move. */
internal fun bookLine(exitPly: Int, san: String, name: String?, games: Int): String =
    "Book until ${moveLabel(exitPly - 1, san)}" + (name?.let { " · $it" } ?: "") +
        if (name != null && games > 0) " · your ${com.abhinavxt.chessview.data.analysis.ordinal(games)} game in this opening" else ""

// ---- Explore mode (side lines) ----

/** A board move at main-line ply [cur] (or inside [v]). While [retrying] at the base position, even the game move opens a line so it can be judged. */
internal fun reviewMove(plies: List<Ply>, cur: Int, v: Variation?, retrying: Boolean, uci: String): Pair<Int?, Variation?> {
    if (!retrying || v != null) return mainlineOrVariation(plies, cur, v, uci)
    val fen = plies.getOrNull(cur)?.fenBefore ?: plies.lastOrNull()?.fenAfter ?: START_FEN
    return null to Variation(cur, emptyList(), -1, LineSource.USER).play(uci, fen).takeIf { it.ucis.isNotEmpty() }
}

/**
 * Plays [pv] from the position shown (inside [v] at its idx, else main-line ply [cur]) as an ENGINE_PV line, showing its
 * first new move. Null when the first move is illegal. [baseFen] is the FEN of the variation's (or [cur]'s) base ply.
 */
internal fun lineVariation(v: Variation?, cur: Int, baseFen: String, pv: List<String>): Variation? {
    var w = v ?: Variation(cur, emptyList(), -1, LineSource.USER)
    val start = w.idx
    pv.take(MAX_ENGINE_PLIES).forEach { w = w.play(it, baseFen) }
    return if (w.idx > start) w.copy(idx = start + 1, source = LineSource.ENGINE_PV) else null
}

/** Survives rotation: "basePly|ucis|idx|SOURCE", or "" for no variation. */
internal fun Variation?.encode(): String = this?.let { "$basePly|${ucis.joinToString(" ")}|$idx|${source.name}" } ?: ""

internal fun decodeVariation(s: String): Variation? {
    val p = s.split('|')
    if (p.size != 4) return null
    val base = p[0].toIntOrNull() ?: return null
    val idx = p[2].toIntOrNull() ?: return null
    val src = LineSource.entries.firstOrNull { it.name == p[3] } ?: return null
    val ucis = p[1].split(' ').filter { it.isNotEmpty() }
    return Variation(base, ucis, idx.coerceIn(-1, ucis.lastIndex), src)
}

/** VariationBar text; [from] is the move that led to the base position, e.g. "23. Rd3" (null at the start). */
internal fun variationTitle(v: Variation, from: String?): String {
    val step = "${v.idx + 1} of ${v.ucis.size}"
    val pos = if (v.idx < 0) "start" else if (v.source == LineSource.USER) "move $step" else step
    return when (v.source) {
        LineSource.USER -> "Your line from ${from ?: "the start"} · $pos"
        LineSource.ENGINE_REFUTATION -> "What ${from ?: "the start"} allowed · $pos"
        LineSource.ENGINE_BEST, LineSource.ENGINE_PV -> "${if (v.source == LineSource.ENGINE_BEST) "Best line" else "Engine line"} from ${from ?: "the start"} · $pos"
    }
}

/** Footer of the lines panel; "deep check" once a FOCUS search has reached its depth. */
internal fun depthFooter(depth: Int, searching: Boolean): String = when {
    searching -> "Depth $depth…"
    depth >= SearchLimits.FOCUS.depth - 2 -> "Depth $depth · deep check"
    else -> "Depth $depth"
}

/** Verdict line of the retry card; null verdict means the engine has not settled yet. */
internal fun retryText(v: RetryVerdict?, bestSan: String?, triedSan: String, score: String?, reply: String?): String = when (v) {
    null -> "Checking…"
    RetryVerdict.BEST -> "Correct! ${bestSan ?: triedSan} is the best move."
    RetryVerdict.GOOD_TOO -> "Good too." + (bestSan?.let { " Best was $it." } ?: "")
    RetryVerdict.PLAYED -> "That's the move you played."
    RetryVerdict.WRONG -> "Not quite: $triedSan" + (score?.let { " is $it" } ?: "") + (reply?.let { " after …$it" } ?: "")
}
