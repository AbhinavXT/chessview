package com.abhinavxt.chessview.data.learn.checks

import com.abhinavxt.chessview.data.insights.Outcome
import com.abhinavxt.chessview.data.learn.Evidence
import com.abhinavxt.chessview.data.learn.LessonCheck
import com.abhinavxt.chessview.data.learn.LessonId
import com.abhinavxt.chessview.data.learn.LessonRules
import com.abhinavxt.chessview.data.learn.notApplicable
import com.abhinavxt.chessview.data.learn.verdict

/** No bad move from any of my positions that was clearly winning. */
private val alertWhenWinning = LessonCheck { i ->
    val winning = i.myPlies.filter { i.myWin(it) >= LessonRules.WINNING_WIN }
    if (winning.isEmpty()) return@LessonCheck notApplicable("You were never clearly better, so this did not come up.")
    val first = winning.first()
    val bad = winning.filter { i.isBad(it) }
    val start = Evidence(first, true, "Clearly better here")
    if (bad.isEmpty() && i.outcome == Outcome.Loss) return@LessonCheck notApplicable(
        "You lost from a clearly better position, but without a clear mistake from it, so there is no habit to point at.")
    if (bad.isEmpty()) return@LessonCheck verdict(true, listOf(start),
        "✓ You were clearly better from move ${i.moveNumber(first)} and kept it together.")
    val b = bad.first()
    val more = if (bad.size > 1) " (${bad.size - 1} more after it)" else ""
    verdict(false, bad.map { Evidence(it, false, "${i.label(it)} from ${i.myWin(it).toInt()}% to ${i.myWin(it + 1).toInt()}%") } + start,
        "✗ You were clearly better from move ${i.moveNumber(first)}; ${i.label(b)} ${if (i.myWin(b + 1) < 50) "threw it away" else "gave some of it back"} " +
            "(${i.myWin(b).toInt()}% → ${i.myWin(b + 1).toInt()}%)$more.")
}

internal val MIDDLEGAME_CHECKS: Map<LessonId, LessonCheck> = mapOf(LessonId.ALERT_WHEN_WINNING to alertWhenWinning)
