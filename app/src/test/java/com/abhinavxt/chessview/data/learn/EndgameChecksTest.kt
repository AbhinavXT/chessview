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

class KingActiveChecksTest {
    private val check = CHECKS.getValue(LessonId.KING_ACTIVE)
    private val walk = "Kf1 Kf8 Ke2 Ke7 Kd3 Kd6 Ke3 Ke6 Kd3 Kd6 Ke3 Ke6".split(' ')

    @Test fun rightWhenTheKingComesToTheCentre() {
        val w = check.check(inputOf(walk, initialFen = "1r4k1/5pp1/7p/8/8/7P/5PP1/1R4K1 w - - 0 1")!!)
        assertEquals("✓ Rule of thumb: your king was active by move 3 (d3).", w.message)
        val b = check.check(inputOf(walk, white = false, initialFen = "1r4k1/5pp1/7p/8/8/7P/5PP1/1R4K1 w - - 0 1")!!)
        assertEquals("✓ Rule of thumb: your king was active by move 3 (d6).", b.message)
        assertTrue(w.success && b.success)
    }

    @Test fun wrongWhenTheKingStaysHome() {
        val v = check.check(inputOf("Ra1 Ra8 Rb1 Rb8 Ra1 Ra8 Rb1 Rb8 Ra1 Ra8 Rb1 Rb8 Ra1 Ra8 Rb1 Rb8".split(' '),
            initialFen = "1r4k1/5pp1/7p/8/8/7P/5PP1/1R4K1 w - - 0 1")!!)
        assertTrue(v.toString(), v.applicable && !v.success)
        assertEquals("✗ Rule of thumb: in the endgame your king stayed on g1 for 8 moves.", v.message)
    }

    @Test fun notApplicableWithQueensOrAShortEndgame() {
        assertFalse(check.check(inputOf(DEVELOPED)!!).applicable)
        assertFalse(check.check(inputOf(ROOK_ENDING_WHITE, initialFen = ROOK_UP_WHITE)!!).applicable)
    }
}

class TechniqueChecksTest {
    private val check = CHECKS.getValue(LessonId.TECHNIQUE)
    private val fen = "8/4k3/8/8/8/6K1/5R2/8 w - - 0 1"
    private val sans = "Rf1 Kd7 Kf4 Ke6 Rf2".split(' ')

    @Test fun rightWhenAWonRookEndingIsWon() {
        val v = check.check(inputOf(sans, initialFen = fen, cp = { 1000 })!!)
        assertTrue(v.toString(), v.applicable && v.success)
        assertEquals("✓ K+R v K from move 1: par was a win; the game was won.", v.message)
    }

    @Test fun wrongWhenItIsDrawn() {
        val v = check.check(inputOf(sans, outcome = Outcome.Draw, initialFen = fen, cp = { if (it <= 4) 1000 else 0 })!!)
        assertTrue(v.toString(), v.applicable && !v.success)
        assertEquals("✗ K+R v K from move 1: par was a win; the game was drawn. 3. Rf2?? let it go.", v.message)
        assertEquals(listOf(false, true), v.evidence.map { it.good })
    }

    @Test fun worksFromTheDefendingSideAndForDraws() {
        val lost = check.check(inputOf(sans, white = false, outcome = Outcome.Loss, initialFen = fen, cp = { 1000 })!!)
        assertTrue(lost.toString(), lost.success)
        assertEquals("✓ K+R v K from move 1: par was a loss; the game was lost.", lost.message)
        assertTrue(check.check(inputOf(sans, outcome = Outcome.Draw, initialFen = fen)!!).success)
    }

    @Test fun notApplicableWithoutABasicEnding() {
        assertFalse(check.check(inputOf(ROOK_ENDING_WHITE, initialFen = ROOK_UP_WHITE)!!).applicable)
    }
}
