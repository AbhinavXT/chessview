package com.abhinavxt.chessview.data.learn

import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.data.analysis.Classification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DrillsTest {
    private fun drill(goal: DrillGoal, max: Int = 10) = Drill("t", "t", "8/8/8/8/8/8/8/8 w - - 0 1", goal, max, "")

    @Test fun everyDrillFenIsLegalAndPlayable() {
        assertEquals(DRILLS.size, DRILLS.map { it.id }.toSet().size)
        DRILLS.forEach { d ->
            val p = Position.fromFen(d.fen)
            assertTrue(d.id, p.legalMoves().isNotEmpty())
            val board = d.fen.substringBefore(' ')
            assertEquals(d.id, 1, board.count { it == 'K' }); assertEquals(d.id, 1, board.count { it == 'k' })
            // The side not to move must not be in check: flip the turn and test.
            val f = d.fen.split(' ').toMutableList().also { it[1] = if (it[1] == "w") "b" else "w" }.joinToString(" ")
            assertTrue(d.id, !Position.fromFen(f).isCheck())
            assertNull(d.id, drillOutcome(d, d.fen, 0, p.whiteToMove, false, 50.0))
        }
    }

    @Test fun lessonLinksPointAtRealDrills() {
        LESSONS.flatMap { it.practice }.filterIsInstance<Practice.Drill>().forEach { assertNotNull(it.drillId, drillById(it.drillId)) }
    }

    @Test fun mateIsGoalForMatingSideAndFailureForMated() {
        val d = drill(DrillGoal.WIN)
        val mated = "7k/6Q1/6K1/8/8/8/8/8 b - - 0 1" // black is mated
        assertEquals(DrillOutcome.GOAL, drillOutcome(d, mated, 5, true, false, null))
        assertEquals(DrillOutcome.FAILED, drillOutcome(d, mated, 5, false, false, null))
    }

    @Test fun stalemateIsADrawGoalAndAWinFailure() {
        val stale = "7k/5Q2/5K2/8/8/8/8/8 b - - 0 1"
        assertEquals(DrillOutcome.FAILED, drillOutcome(drill(DrillGoal.WIN), stale, 5, true, false, null))
        assertEquals(DrillOutcome.GOAL, drillOutcome(drill(DrillGoal.DRAW), stale, 5, false, false, null))
        assertEquals(DrillOutcome.GOAL, drillOutcome(drill(DrillGoal.DRAW), "8/8/8/4k3/8/8/8/K7 w - - 0 1", 5, true, false, null)) // bare kings
    }

    @Test fun promotionWinsOnlyWhenStillWinning() {
        val fen = "Q7/8/4k3/8/8/8/8/K7 b - - 0 1"
        val d = drill(DrillGoal.WIN)
        assertEquals(DrillOutcome.GOAL, drillOutcome(d, fen, 3, true, true, 95.0))
        assertNull(drillOutcome(d, fen, 3, true, true, 80.0))
        assertNull(drillOutcome(d, fen, 3, true, false, 95.0))
    }

    @Test fun plyLimit() {
        val fen = "4k3/8/4K3/4P3/8/8/8/8 w - - 0 1"
        assertEquals(DrillOutcome.LIMIT, drillOutcome(drill(DrillGoal.WIN, 10), fen, 10, true, false, 99.0))
        assertNull(drillOutcome(drill(DrillGoal.WIN, 10), fen, 9, true, false, 99.0))
        assertEquals(DrillOutcome.GOAL, drillOutcome(drill(DrillGoal.DRAW, 10), fen, 10, true, false, 20.0))
        assertEquals(DrillOutcome.LIMIT, drillOutcome(drill(DrillGoal.DRAW, 10), fen, 10, true, false, 10.0))
    }

    @Test fun resultClassChange() {
        assertEquals(ResultClass.WON, resultClass(90.0)); assertEquals(ResultClass.DRAWN, resultClass(50.0)); assertEquals(ResultClass.LOST, resultClass(5.0))
        assertEquals("That lets the win slip (now 0.0)", slipMessage(Classification.BLUNDER, 95.0, 50.0, "0.0"))
        assertEquals("That loses the draw (now -4.0)", slipMessage(Classification.MISTAKE, 50.0, 10.0, "-4.0"))
        assertNull(slipMessage(Classification.BLUNDER, 95.0, 80.0, "3.0")) // still won
        assertNull(slipMessage(Classification.INACCURACY, 95.0, 50.0, "0.0")) // too small a flaw to warn about
        assertNull(slipMessage(Classification.MISTAKE, 50.0, 60.0, "1.0"))
    }
}
