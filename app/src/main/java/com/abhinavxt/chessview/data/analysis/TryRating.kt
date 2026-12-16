package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity

/** [provisional]: the search behind the "after" score is still running or shallow. */
data class TryRating(val cls: Classification, val drop: Double, val provisional: Boolean)

const val TRY_MIN_DEPTH = 12

/** Scores are (cp, mate), White POV. Null when a score is missing or [fenBefore]/[move] is invalid. */
fun rateTry(
    fenBefore: String, before: Pair<Int?, Int?>?, bestBefore: String?, move: String,
    after: Pair<Int?, Int?>?, afterDepth: Int, afterFinal: Boolean,
): TryRating? {
    if (before == null || after == null || (before.first == null && before.second == null) ||
        (after.first == null && after.second == null)) return null
    return try {
        val pos = Position.fromFen(fenBefore)
        val next = pos.play(move)
        val white = pos.whiteToMove
        val drop = winDrop(winPercent(before.first, before.second, white), winPercent(after.first, after.second, next.whiteToMove), white)
        val mates = next.legalMoves().isEmpty() && next.isCheck()
        TryRating(classify(move, bestBefore, drop, mates), drop, !afterFinal || afterDepth < TRY_MIN_DEPTH)
    } catch (_: IllegalArgumentException) { null }
}

enum class RetryVerdict { BEST, GOOD_TOO, PLAYED, WRONG }

/** Null while the verdict needs a final [rating] that has not arrived. */
fun judgeRetry(row: PlyAnalysisEntity, move: String, rating: TryRating?): RetryVerdict? = when {
    move == row.bestMove -> RetryVerdict.BEST
    move == row.move -> RetryVerdict.PLAYED
    move == row.secondMove && (row.cp2 != null || row.mate2 != null) && (row.cp != null || row.mate != null) && run {
        val white = !row.fen.split(' ').getOrNull(1).equals("b")
        winDrop(winPercent(row.cp, row.mate, white), winPercent(row.cp2, row.mate2, white), white) <= PuzzleRules.ACCEPT
    } -> RetryVerdict.GOOD_TOO
    rating == null || rating.provisional -> null
    rating.drop <= PuzzleRules.ACCEPT -> RetryVerdict.GOOD_TOO
    else -> RetryVerdict.WRONG
}
