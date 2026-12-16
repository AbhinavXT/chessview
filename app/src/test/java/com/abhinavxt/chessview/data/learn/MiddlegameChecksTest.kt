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
        assertEquals("✗ You were clearly better from move 5; 8. Bh4?? threw it away (81% → 40%).", w.message)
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

class TradesChecksTest {
    private val check = CHECKS.getValue(LessonId.TRADES)
    private val tradeUp = "4r1k1/5ppp/8/4n3/8/5N2/PPP2PPP/3R2K1 w - - 0 1"
    private val tradeDown = "4r1k1/5ppp/8/4n3/8/5N2/PPP1BPPP/3R2K1 b - - 0 1"

    @Test fun rightWhenTradingWhileAhead() {
        val v = check.check(inputOf("Nxe5 Rxe5 Rd2 Kf8 Kf1 Ke7".split(' '), initialFen = tradeUp)!!)
        assertTrue(v.toString(), v.applicable && v.success)
        assertTrue(v.message, v.message.startsWith("✓ Rule of thumb: you traded pieces when ahead (1. Nxe5"))
    }

    @Test fun wrongWhenTradingWhileBehind() {
        val v = check.check(inputOf("Nxf3+ Bxf3 Kf8 Rd2 Ke7 Kf1".split(' '), white = false, initialFen = tradeDown, cp = { if (it == 0) 0 else 300 })!!)
        assertTrue(v.toString(), v.applicable && !v.success)
        assertTrue(v.message, v.message.contains("traded pieces while you were 6 points behind in material"))
        assertEquals(0, v.evidence.first().ply)
    }

    @Test fun engineBestMoveOverridesTheRule() {
        val v = check.check(inputOf("Nxf3+ Bxf3 Kf8 Rd2 Ke7 Kf1".split(' '), white = false, initialFen = tradeDown, best = mapOf(0 to "e5f3"))!!)
        assertTrue(v.toString(), v.applicable && v.success)
    }

    @Test fun wrongWhenAheadForLongWithoutTradingAndNotWinning() {
        val sans = (ROOK_ENDING_WHITE + "Rd5+ Ke6".split(' '))
        val draw = check.check(inputOf(sans, outcome = Outcome.Draw, initialFen = ROOK_UP_WHITE)!!)
        assertTrue(draw.toString(), draw.applicable && !draw.success)
        assertTrue(draw.message, draw.message.contains("ahead in material from move 1 for 6 moves") && draw.message.endsWith("drawn."))
        val win = check.check(inputOf(sans, outcome = Outcome.Win, initialFen = ROOK_UP_WHITE)!!)
        assertTrue(win.toString(), win.applicable && win.success)
    }

    @Test fun notApplicableWhenMaterialIsLevelOrStillOpening() {
        assertFalse(check.check(inputOf(DEVELOPED)!!).applicable)
    }
}

class RookFilesChecksTest {
    private val check = CHECKS.getValue(LessonId.ROOK_FILES)
    private val fen = "r4rk1/ppq2ppp/2p2n2/8/8/2P2N2/PPQ2PPP/R4RK1 w - - 0 1"
    private val shuffle = "Qb3 Qb6 Qc2 Qc7".split(' ')

    @Test fun rightWhenARookTakesAnOpenFile() {
        val sans = "Rfd1 Rfd8".split(' ') + (shuffle + shuffle + shuffle + shuffle).take(14)
        val v = check.check(inputOf(sans, initialFen = fen)!!)
        assertTrue(v.toString(), v.applicable && v.success)
        assertEquals("✓ Rule of thumb: you put a rook on an open file (after 1. Rfd1).", v.message)
    }

    @Test fun wrongWhenRooksStayOffOpenFiles() {
        val v = check.check(inputOf(shuffle + shuffle + shuffle + shuffle, initialFen = fen)!!)
        assertTrue(v.toString(), v.applicable && !v.success)
        assertEquals(listOf(false), v.evidence.map { it.good })
        assertTrue(v.message.startsWith("✗ Rule of thumb:"))
    }

    @Test fun notApplicableWhenTheMiddlegameIsShort() {
        assertFalse(check.check(inputOf(shuffle, initialFen = fen)!!).applicable)
    }
}
