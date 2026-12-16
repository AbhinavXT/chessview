package com.abhinavxt.chessview.data.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import com.abhinavxt.chessview.data.insights.Outcome
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MiddlegameChecksTest {
    private val check = CHECKS.getValue(LessonId.ALERT_WHEN_WINNING)

    // White is clearly better (+4) from row 8; Black from row 8 when [white] is false.
    private fun ahead(white: Boolean, collapseAt: Int? = null) = { row: Int ->
        val lead = if (row < 8) 0 else 400
        val v = if (collapseAt != null && row > collapseAt) -100 else lead
        if (white) v else -v
    }

    @Test fun rightWhenTheLeadIsKept() {
        for (white in listOf(true, false)) {
            val v = check.check(inputOf(DEVELOPED, white = white, cp = ahead(white))!!)
            assertTrue(v.toString(), v.applicable && v.success)
            assertEquals(listOf(true), v.evidence.map { it.good })
            assertTrue(v.message, v.message.startsWith("✓ You were clearly better from move "))
        }
    }

    @Test fun wrongWhenAWinningPositionIsThrownAway() {
        val w = check.check(inputOf(DEVELOPED, white = true, cp = ahead(true, collapseAt = 14))!!)
        assertTrue(w.applicable && !w.success)
        assertEquals("✗ You were clearly better from move 5; 8. Bh4?? gave some of it back (81% → 40%).", w.message)
        assertEquals(listOf(false, true), w.evidence.map { it.good })
        assertEquals(14, w.evidence.first().ply)
        val b = check.check(inputOf(DEVELOPED, white = false, cp = ahead(false, collapseAt = 15))!!)
        assertTrue(b.applicable && !b.success)
        assertEquals(15, b.evidence.first().ply)
        assertTrue(b.message, b.message.contains("8... Bg4"))
    }

    @Test fun notApplicableWhenNeverClearlyBetter() {
        for (white in listOf(true, false)) {
            val v = check.check(inputOf(DEVELOPED, white = white, cp = { 100 })!!)
            assertFalse(v.applicable)
            assertEquals("You were never clearly better, so this did not come up.", v.message)
        }
    }

    @Test fun missingScoresGiveNoInput() {
        assertNull(inputOf(DEVELOPED, cp = { if (it == 5) null else 0 }))
    }

    @Test fun lostWithoutAFlawIsNotPraised() {
        for (white in listOf(true, false)) {
            val v = check.check(inputOf(DEVELOPED, white = white, outcome = Outcome.Loss, cp = ahead(white))!!)
            assertFalse(v.toString(), v.applicable)
        }
    }
}
