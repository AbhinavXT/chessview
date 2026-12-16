package com.abhinavxt.chessview.data.insights

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClocksTest {
    private fun pgn(body: String) = "[Event \"x\"]\n[TimeControl \"600+5\"]\n\n$body"

    @Test fun timeSpentUsesOwnPreviousClockAndIncrement() {
        // White: 600 -> 0:09:57 means 3s spent + 5 inc... = 8s; Black's first move 600 -> 0:09:50 = 15s.
        val p = pgn("1. e4 {[%clk 0:09:57]} 1... e5 {[%clk 0:09:50]} 2. Nf3 {[%clk 0:09:50.5]} 2... Nc6 {[%clk 0:09:40]} 1-0")
        assertEquals(listOf(8, 15, 12, 15), moveTimes(p, "600+5"))
    }

    @Test fun missingClockGivesNullForThatAndNextOwnMove() {
        val p = pgn("1. e4 e5 {[%clk 0:09:50]} 2. Nf3 {[%clk 0:09:00]} Nc6 {[%clk 0:09:40]}")
        assertEquals(listOf(null, 15, null, 15), moveTimes(p, "600+5"))
    }

    @Test fun dailyAndBadTimeControlGiveNulls() {
        val p = pgn("1. e4 {[%clk 0:09:57]} e5 {[%clk 0:09:50]}")
        assertEquals(listOf(null, null), moveTimes(p, "1/86400"))
        assertEquals(listOf(null, null), moveTimes(p, "abc"))
    }

    @Test fun variationsAndResultAreIgnored() {
        val p = pgn("1. e4 {[%clk 0:09:57]} (1. d4 {[%clk 0:01:00]}) 1... e5 {[%clk 0:09:50]} 1/2-1/2")
        assertEquals(2, moveTimes(p, "600+5").size)
    }

    @Test fun longThinkIsOverAFifthOfRemaining() {
        val p = pgn("1. e4 {[%clk 0:07:30]} e5 {[%clk 0:09:55]}")
        val s = moveSpent(p, "600+0")
        assertTrue(s[0]!!.long); assertFalse(s[1]!!.long)
        assertEquals("1m 05s", formatSpent(65)); assertEquals("14s", formatSpent(14))
    }

    @Test fun shortThinkBelowFloorIsNotLong() {
        val s = moveSpent(pgn("1. e4 {[%clk 0:00:03]}"), "10+0") // 7s of 10s left is over 20% but under the floor
        assertFalse(s[0]!!.long)
    }

    @Test fun semicolonCommentsAreSkipped() {
        val p = pgn("1. e4 {[%clk 0:09:57]} ; see e5 Nf3 here\n1... e5 {[%clk 0:09:50]}")
        assertEquals(listOf(8, 15), moveTimes(p, "600+5"))
    }

    @Test fun clockBeforeIsTheOwnPreviousClock() {
        val p = pgn("1. e4 {[%clk 0:09:57]} 1... e5 {[%clk 0:09:50]} 2. Nf3 {[%clk 0:09:50.5]} 2... Nc6 {[%clk 0:09:40]} 1-0")
        assertEquals(listOf(600, 600, 597, 590), clockBefore(p, "600+5"))
        assertEquals(listOf(null, null, null, null), clockBefore(p, "1/86400"))
        assertEquals(listOf(600, 600, null, 590), clockBefore(pgn("1. e4 e5 {[%clk 0:09:50]} 2. Nf3 Nc6"), "600+5"))
    }
}
