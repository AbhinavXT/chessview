package com.abhinavxt.chessview.data.learn

import com.abhinavxt.chessview.data.insights.EndReason
import com.abhinavxt.chessview.data.insights.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TacticsChecksTest {
    private val hang = CHECKS.getValue(LessonId.NO_HANGING)
    private val clock = CHECKS.getValue(LessonId.CLOCK_RESERVE)

    // White's Qd5 walks into ...Bxd5 (and the mirror for Black).
    private fun hung(white: Boolean) = if (white)
        inputOf("Qd5 Bxd5 Ra2 Be4".split(' '), initialFen = "4k3/1b6/8/8/8/8/8/R2QK3 w - - 0 1", cp = { if (it == 0) 0 else -800 },
            best = mapOf(0 to "d1d2", 1 to "b7d5"), pv = mapOf(1 to "b7d5 a1a2 d5e4"))!!
    else
        inputOf("Qd4 Bxd4 Ra7 Be5".split(' '), white = false, initialFen = "r2qk3/8/8/8/8/8/1B6/4K3 b - - 0 1", cp = { if (it == 0) 0 else 800 },
            best = mapOf(0 to "d8d7", 1 to "b2d4"), pv = mapOf(1 to "b2d4 a8a7 d4e5"))!!

    @Test fun hangingIsWrongForBothColours() {
        for (white in listOf(true, false)) {
            val v = hang.check(hung(white))
            assertTrue(v.toString(), v.applicable && !v.success)
            assertEquals(listOf(0), v.evidence.map { it.ply })
            val move = if (white) "1. Qd5??" else "1... Qd4??"
            assertTrue(v.message, v.message.startsWith("✗ $move left a piece to be taken"))
            assertTrue(v.message, v.message.contains("took it"))
        }
    }

    @Test fun noHangingIsRightOverATenMoveGame() {
        for (white in listOf(true, false)) {
            val v = hang.check(inputOf(DEVELOPED, white = white)!!)
            assertTrue(v.applicable && v.success)
            assertEquals("✓ You did not hang a piece in 10 moves.", v.message)
        }
    }

    @Test fun noHangingNotApplicableInAShortGame() {
        val v = hang.check(inputOf(DEVELOPED.take(11))!!)
        assertFalse(v.applicable)
    }

    @Test fun missingReplyLineDoesNotThrow() {
        val i = hung(true)
        val bare = LessonInput(i.game, i.rows.map { it.copy(pv = "", bestMove = null) }, true, i.outcome, i.endReason, i.summary, i.cls, i.clocks, i.spent, i.baseSecs)
        hang.check(bare) // no reply line: must not throw
    }

    // Clock after each ply: 180s base, burning [per] seconds a ply.
    private fun timed(white: Boolean, per: Int, outcome: Outcome = Outcome.Win, end: EndReason = EndReason.Resignation, tc: String = "180",
                      cp: (Int) -> Int = { 0 }, sans: List<String> = DEVELOPED, withClock: Boolean = true) =
        inputOf(sans, white = white, outcome = outcome, end = end, timeControl = tc, cp = cp,
            clockAfter = if (withClock) { i -> maxOf(0, 180 - per * (i + 1)) } else null)!!

    @Test fun clockKeptIsRight() {
        for (white in listOf(true, false)) {
            val v = clock.check(timed(white, 3))
            assertTrue(v.toString(), v.applicable && v.success)
            assertTrue(v.message, v.message.startsWith("✓ You stayed above 10% of your clock"))
        }
    }

    @Test fun clockRunningLowIsWrong() {
        // The drop at the low-clock move is a blunder for White (row 18) or Black (row 19).
        for (white in listOf(true, false)) {
            val low = if (white) 18 else 19
            val v = clock.check(timed(white, 10, cp = { r -> if (r <= low) 0 else if (white) -300 else 300 }))
            assertTrue(v.toString(), v.applicable && !v.success)
            assertEquals(low, v.evidence[0].ply)
            assertTrue(v.message, v.message.startsWith("✗ Under 10% from move 10 ("))
            assertTrue(v.message, v.message.contains("; 1 of your 1 mistakes came after that."))
        }
    }

    @Test fun losingOnTimeIsWrong() {
        val v = clock.check(timed(true, 10, Outcome.Loss, EndReason.Timeout))
        assertTrue(!v.success && v.message.endsWith(", and you lost on time."))
    }

    @Test fun clockNotApplicable() {
        for (white in listOf(true, false)) {
            assertEquals("Clocks are not used in daily games.", clock.check(timed(white, 3, tc = "1/86400")).message)
            assertEquals("This game has no clock times.", clock.check(timed(white, 3, withClock = false)).message)
            assertEquals("The game was too short for the clock to matter.", clock.check(timed(white, 3, sans = DEVELOPED.take(11))).message)
        }
    }

    @Test fun missingClocksButFlaggedStillHasNothingToJudge() {
        assertFalse(clock.check(timed(true, 3, Outcome.Loss, EndReason.Timeout, withClock = false)).applicable)
    }
}
