package com.abhinavxt.chessview.data.puzzles

import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Glicko-1 rating: [r] rating, [rd] rating deviation. */
data class PuzzleRating(val r: Double = 1500.0, val rd: Double = 350.0) {
    /** Shown with a "?" while still uncertain, as on Lichess. */
    val provisional get() = rd > 110
    val display get() = r.roundToInt()
}

private const val PUZZLE_RD = 80.0
private const val RD_MAX = 350.0
private const val RD_MIN = 60.0
private const val RD_PER_DAY = 15.0
private val Q = ln(10.0) / 400

/** RD grows with idle time, capped at 350. */
fun PuzzleRating.idle(days: Double): PuzzleRating = copy(rd = sqrt(rd * rd + RD_PER_DAY * RD_PER_DAY * days).coerceAtMost(RD_MAX))

/** One game against a puzzle rated [puzzleRating]; RD shrinks, floored at 60. */
fun PuzzleRating.update(puzzleRating: Int, solved: Boolean): PuzzleRating {
    val g = 1 / sqrt(1 + 3 * Q * Q * PUZZLE_RD * PUZZLE_RD / (PI * PI))
    val e = 1 / (1 + 10.0.pow(-g * (r - puzzleRating) / 400))
    val d2inv = Q * Q * g * g * e * (1 - e)
    val denom = 1 / (rd * rd) + d2inv
    return PuzzleRating(r + Q / denom * g * ((if (solved) 1.0 else 0.0) - e), sqrt(1 / denom).coerceAtLeast(RD_MIN))
}
