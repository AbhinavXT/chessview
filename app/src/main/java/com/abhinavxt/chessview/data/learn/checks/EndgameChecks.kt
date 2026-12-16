package com.abhinavxt.chessview.data.learn.checks

import com.abhinavxt.chessview.data.analysis.Phase
import com.abhinavxt.chessview.data.analysis.isFlaw
import com.abhinavxt.chessview.data.insights.EndReason
import com.abhinavxt.chessview.data.insights.Outcome
import com.abhinavxt.chessview.data.learn.Evidence
import com.abhinavxt.chessview.data.learn.LessonCheck
import com.abhinavxt.chessview.data.learn.LessonId
import com.abhinavxt.chessview.data.learn.LessonRules
import com.abhinavxt.chessview.data.learn.clockText
import com.abhinavxt.chessview.data.learn.notApplicable
import com.abhinavxt.chessview.data.learn.verdict

/** Two of my consecutive endgame moves from a clearly winning position, and the game was won. */
private val convertEndgame = LessonCheck { i ->
    val mine = i.myPlies
    fun winning(p: Int) = i.summary.phases[p] == Phase.ENDGAME && i.myWin(p) >= LessonRules.ENDGAME_WIN
    val start = mine.firstOrNull { p -> (0 until LessonRules.ENDGAME_CONSECUTIVE).all { k -> (p + 2 * k) in mine && winning(p + 2 * k) } }
        ?: return@LessonCheck notApplicable("You had no winning endgame, so this did not come up.")
    val from = "Winning endgame from move ${i.moveNumber(start)} (${i.myWin(start).toInt()}%)"
    val good = Evidence(start, true, "Winning endgame")
    if (i.outcome == Outcome.Win) return@LessonCheck verdict(true, listOf(good), "✓ $from, and you won it.")
    val result = if (i.outcome == Outcome.Draw) "drawn" else "lost"
    val worst = mine.filter { it >= start && it + 1 < i.rows.size }.maxByOrNull { i.myWin(it) - i.myWin(it + 1) }
        ?.takeIf { i.cls.getOrNull(it)?.isFlaw == true }
    val flagged = i.outcome == Outcome.Loss && i.endReason == EndReason.Timeout
    val clock = mine.last().let { i.clocks.getOrNull(it) }
    val ev = listOfNotNull(
        worst?.let { Evidence(it, false, "${i.label(it)} from ${i.myWin(it).toInt()}% to ${i.myWin(it + 1).toInt()}%") },
        if (flagged) Evidence(mine.last(), false, "Lost on time" + (clock?.let { " with ${clockText(it)} left on the move before" } ?: "")) else null,
        good,
    )
    val tail = listOfNotNull(worst?.let { "${i.label(it)} let it go" }, if (flagged) "you lost on time" else null).joinToString("; ")
    verdict(false, ev, "✗ $from, $result." + if (tail.isNotEmpty()) " ${tail.replaceFirstChar { it.uppercase() }}." else " The winning position slipped away.")
}

internal val ENDGAME_CHECKS: Map<LessonId, LessonCheck> = mapOf(LessonId.CONVERT_ENDGAME to convertEndgame)
