package com.abhinavxt.chessview.data.insights

private const val MIN_LOSSES = 3
private const val WINDOW_SEC = 3 * 3600L

/**
 * The length of the current losing run when it warrants a break reminder, else null.
 * [games] are newest first; the run must have 3+ games, end within 3 h of [nowSec], and start after
 * [lastNudgedStart] (the first game of the run last nudged), so one streak nudges once.
 */
fun lossStreak(games: List<MyGame>, nowSec: Long, lastNudgedStart: Long): Int? {
    val n = games.takeWhile { it.outcome == Outcome.Loss }.size
    if (n < MIN_LOSSES || games[0].endTime < nowSec - WINDOW_SEC || games[n - 1].endTime <= lastNudgedStart) return null
    return n
}
