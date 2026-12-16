package com.abhinavxt.chessview.data.analysis

import org.junit.Assert.assertEquals
import org.junit.Test

class ClassificationTest {
    private fun c(drop: Double) = classify("a2a3", "e2e4", drop)

    @Test fun boundaries() {
        assertEquals(Classification.GOOD, c(4.99))
        assertEquals(Classification.GOOD, c(2.0))
        assertEquals(Classification.EXCELLENT, c(1.99))
        assertEquals(Classification.INACCURACY, c(5.0))
        assertEquals(Classification.INACCURACY, c(9.99))
        assertEquals(Classification.MISTAKE, c(10.0))
        assertEquals(Classification.MISTAKE, c(14.99))
        assertEquals(Classification.BLUNDER, c(15.0))
        assertEquals(Classification.EXCELLENT, c(-3.0))
    }

    @Test fun bestMoveWinsOverDrop() {
        assertEquals(Classification.BEST, classify("e2e4", "e2e4", 30.0))
        assertEquals(Classification.EXCELLENT, classify("e2e4", null, 0.0))
    }

    @Test fun matingMoveIsBest() {
        assertEquals(Classification.BEST, classify("d4c2", "a1a8", 0.0, givesMate = true))
        assertEquals(Classification.EXCELLENT, classify("d4c2", "a1a8", 0.0))
    }

    @Test fun winPercentValues() {
        assertEquals(50.0, winPercent(0, null, true), 1e-9)
        assertEquals(winPercent(1000, null, true), winPercent(5000, null, true), 1e-9)
        assertEquals(100.0 - winPercent(300, null, true), winPercent(-300, null, true), 1e-9)
    }

    @Test fun mate() {
        assertEquals(100.0, winPercent(null, 3, true), 0.0)
        assertEquals(0.0, winPercent(null, -2, true), 0.0)
        assertEquals(0.0, winPercent(null, 0, whiteToMove = true), 0.0)
        assertEquals(100.0, winPercent(null, 0, whiteToMove = false), 0.0)
    }

    @Test fun zeroToMinus300IsBlunderForWhite() {
        assertEquals(Classification.BLUNDER, c(winDrop(winPercent(0, null, true), winPercent(-300, null, true), true)))
    }

    @Test fun blackPov() {
        // Black moves and the eval goes 0 -> +300 for White: a blunder for Black.
        assertEquals(Classification.BLUNDER, c(winDrop(winPercent(0, null, true), winPercent(300, null, true), false)))
        // Black improving 0 -> -300 is a negative drop.
        assertEquals(Classification.EXCELLENT, c(winDrop(winPercent(0, null, true), winPercent(-300, null, true), false)))
    }

    @Test fun winningPositionBarelyMoves() {
        assertEquals(Classification.GOOD, c(winDrop(winPercent(900, null, true), winPercent(700, null, true), true)))
    }

    @Test fun plus900ToPlus600IsInaccuracy() {
        assertEquals(Classification.INACCURACY, c(winDrop(winPercent(900, null, true), winPercent(600, null, true), true)))
    }

    @Test fun whiteMatingMoveIsNotBlunder() {
        // After White mates, Black is to move with mate = 0: White win% must be 100.
        val after = winPercent(null, 0, whiteToMove = false)
        val drop = winDrop(winPercent(null, 1, true), after, true)
        assertEquals(Classification.EXCELLENT, c(drop))
    }

    @Test fun missedMateIsBlunder() {
        assertEquals(Classification.BLUNDER, c(winDrop(winPercent(null, 2, true), winPercent(100, null, true), true)))
        assertEquals(Classification.BLUNDER, c(winDrop(winPercent(null, -2, true), winPercent(-100, null, true), false)))
    }
}
