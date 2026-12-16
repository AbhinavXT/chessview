package com.abhinavxt.chessview.data.learn

import com.abhinavxt.chessview.data.insights.EndReason
import com.abhinavxt.chessview.data.insights.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EndgameChecksTest {
    private val check = CHECKS.getValue(LessonId.CONVERT_ENDGAME)

    private fun input(white: Boolean, cp: (Int) -> Int?, outcome: Outcome = Outcome.Win, end: EndReason = EndReason.Resignation, clock: ((Int) -> Int)? = null) =
        inputOf(if (white) ROOK_ENDING_WHITE else ROOK_ENDING_BLACK, white = white, outcome = outcome, end = end,
            initialFen = if (white) ROOK_UP_WHITE else ROOK_UP_BLACK, cp = { c -> cp(c)?.let { if (white) it else -it } }, clockAfter = clock)

    @Test fun rightWhenTheWinIsConverted() {
        for (white in listOf(true, false)) {
            val v = check.check(input(white, { 600 })!!)
            assertTrue(v.toString(), v.applicable && v.success)
            assertEquals("✓ Winning endgame from move 1 (90%), and you won it.", v.message)
        }
    }

    @Test fun wrongWhenItIsDrawn() {
        for (white in listOf(true, false)) {
            val v = check.check(input(white, { if (it <= 6) 600 else 0 }, Outcome.Draw, EndReason.Agreement)!!)
            assertTrue(v.applicable && !v.success)
            val move = if (white) "4. Ke3??" else "4... Rd3+??"
            assertEquals("✗ Winning endgame from move 1 (90%), drawn. $move let it go.", v.message)
            assertEquals(listOf(false, true), v.evidence.map { it.good })
        }
    }

    @Test fun wrongWhenFlaggedInAWinningEndgame() {
        val v = check.check(input(true, { 600 }, Outcome.Loss, EndReason.Timeout, clock = { 60 - it * 6 })!!)
        assertTrue(v.applicable && !v.success)
        assertTrue(v.message, v.message.contains("lost.") && v.message.contains("You lost on time"))
        assertTrue(v.evidence.first().note.startsWith("Lost on time"))
    }

    @Test fun notApplicableWithoutTwoWinningMoves() {
        for (white in listOf(true, false)) {
            assertFalse(check.check(input(white, { 0 })!!).applicable)
            // Winning only at row 0 (one move), then level.
            assertFalse(check.check(input(white, { if (it == 0) 600 else 0 })!!).applicable)
        }
        // A winning middlegame is not an endgame.
        val v = check.check(inputOf(DEVELOPED, cp = { 600 })!!)
        assertFalse(v.applicable)
        assertEquals("You had no winning endgame, so this did not come up.", v.message)
    }

    @Test fun missingScoresGiveNoInput() {
        assertNull(input(true, { if (it == 3) null else 600 }))
    }

    @Test fun drawnWithoutAFlawBlamesNoMove() {
        val v = check.check(input(true, { 600 }, Outcome.Draw, EndReason.Agreement)!!)
        assertTrue(v.applicable && !v.success)
        assertEquals("✗ Winning endgame from move 1 (90%), drawn. The winning position slipped away.", v.message)
        assertEquals(listOf(true), v.evidence.map { it.good })
    }
}
