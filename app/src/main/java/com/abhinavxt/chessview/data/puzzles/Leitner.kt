package com.abhinavxt.chessview.data.puzzles

private const val DAY = 24L * 60 * 60 * 1000
private val INTERVALS = longArrayOf(0, DAY, 3 * DAY, 7 * DAY, 21 * DAY)

/** Leitner step: solved on the first try moves up a box (max 4), any failure resets to 0. Returns (box, dueAt). */
fun nextReview(box: Int, solved: Boolean, now: Long): Pair<Int, Long> {
    val b = if (solved) (box + 1).coerceIn(0, INTERVALS.lastIndex) else 0
    return b to now + INTERVALS[b]
}
