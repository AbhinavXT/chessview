package com.abhinavxt.chessview.data.learn.checks

import com.abhinavxt.chessview.data.analysis.Cause
import com.abhinavxt.chessview.data.analysis.sanLine
import com.abhinavxt.chessview.data.insights.EndReason
import com.abhinavxt.chessview.data.insights.Outcome
import com.abhinavxt.chessview.data.learn.Evidence
import com.abhinavxt.chessview.data.learn.LessonCheck
import com.abhinavxt.chessview.data.learn.LessonId
import com.abhinavxt.chessview.data.learn.LessonRules
import com.abhinavxt.chessview.data.learn.clockText
import com.abhinavxt.chessview.data.learn.notApplicable
import com.abhinavxt.chessview.data.learn.verdict

/** None of my flawed moves hung a piece, per [com.abhinavxt.chessview.data.analysis.insight]. */
private val noHanging = LessonCheck { i ->
    val hung = i.insights.filter { it.value.cause == Cause.HUNG_PIECE }.keys.sorted()
    if (hung.isEmpty() && i.myPlies.size < LessonRules.HANG_MIN_MOVES) return@LessonCheck notApplicable("The game was too short for this to come up.")
    if (hung.isEmpty()) return@LessonCheck verdict(true, emptyList(), "✓ You did not hang a piece in ${i.myPlies.size} moves.")
    val first = hung.first()
    val reply = i.insights.getValue(first).refutation.firstOrNull()?.takeIf { it.length >= 4 }
        ?.let { " (the reply ${sanLine(i.rows[first + 1].fen, listOf(it))} took it)" } ?: ""
    val more = if (hung.size > 1) " and ${hung.size - 1} more time${if (hung.size > 2) "s" else ""}" else ""
    verdict(false, hung.map { Evidence(it, false, "${i.label(it)} left a piece to be taken") },
        "✗ ${i.label(first)} left a piece to be taken$reply$more.")
}

/** My clock stayed above [LessonRules.CLOCK_SHARE] of the base time, and I did not lose on time. */
private val clockReserve = LessonCheck { i ->
    val base = i.baseSecs ?: return@LessonCheck notApplicable("Clocks are not used in daily games.")
    // the first clock before a move is the base time even without comments, so skip it
    if (i.myPlies.drop(1).all { i.clocks.getOrNull(it) == null }) return@LessonCheck notApplicable("This game has no clock times.")
    val flagged = i.outcome == Outcome.Loss && i.endReason == EndReason.Timeout
    if (i.myPlies.size < LessonRules.CLOCK_MIN_MOVES && !flagged) return@LessonCheck notApplicable("The game was too short for the clock to matter.")
    val limit = LessonRules.CLOCK_SHARE * base
    val low = i.myPlies.firstOrNull { (i.clocks.getOrNull(it) ?: Int.MAX_VALUE) < limit }
    if (low == null && !flagged) {
        val min = i.myPlies.mapNotNull { i.clocks.getOrNull(it) }.min()
        return@LessonCheck verdict(true, emptyList(), "✓ You stayed above ${(LessonRules.CLOCK_SHARE * 100).toInt()}% of your clock (lowest ${clockText(min)} before a move).")
    }
    val afterBad = if (low == null) emptyList() else i.myPlies.filter { it >= low && i.isBad(it) }
    val ev = listOfNotNull(
        low?.let { Evidence(it, false, "Only ${clockText(i.clocks[it]!!)} left") },
        if (flagged) Evidence(i.myPlies.last(), false, "Lost on time") else null,
    ) + afterBad.take(LessonRules.MAX_BAD_AFTER_LOW_CLOCK).map { Evidence(it, false, "${i.label(it)} on a low clock") }
    val allBad = i.myPlies.count { i.isBad(it) }
    val msg = StringBuilder("✗ ")
    if (low != null) {
        msg.append("Under ${(LessonRules.CLOCK_SHARE * 100).toInt()}% from move ${i.moveNumber(low)} (${clockText(i.clocks[low]!!)} left)")
        if (allBad > 0) msg.append("; ${afterBad.size} of your $allBad mistakes came after that")
        if (flagged) msg.append(", and you lost on time")
    } else msg.append("You lost on time")
    verdict(false, ev, msg.append('.').toString())
}

internal val TACTICS_CHECKS: Map<LessonId, LessonCheck> = mapOf(
    LessonId.NO_HANGING to noHanging,
    LessonId.CLOCK_RESERVE to clockReserve,
)
