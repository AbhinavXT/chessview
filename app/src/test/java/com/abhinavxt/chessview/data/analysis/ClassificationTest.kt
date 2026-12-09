package com.abhinavxt.chessview.data.analysis

import org.junit.Assert.assertEquals
import org.junit.Test

class ClassificationTest {
    private fun c(drop: Double) = classify("a2a3", "e2e4", drop)

    @Test fun boundaries() {
        assertEquals(Classification.GOOD, c(4.99))
        assertEquals(Classification.INACCURACY, c(5.0))
        assertEquals(Classification.INACCURACY, c(9.99))
        assertEquals(Classification.MISTAKE, c(10.0))
        assertEquals(Classification.MISTAKE, c(14.99))
        assertEquals(Classification.BLUNDER, c(15.0))
        assertEquals(Classification.GOOD, c(-3.0))
    }

    @Test fun bestMoveWinsOverDrop() {
        assertEquals(Classification.BEST, classify("e2e4", "e2e4", 30.0))
        assertEquals(Classification.GOOD, classify("e2e4", null, 0.0))
    }

    @Test fun winPercentValues() {
        assertEquals(50.0, winPercent(0, null), 1e-9)
        assertEquals(winPercent(1000, null), winPercent(5000, null), 1e-9)
        assertEquals(100.0 - winPercent(300, null), winPercent(-300, null), 1e-9)
    }

    @Test fun mate() {
        assertEquals(100.0, winPercent(null, 3), 0.0)
        assertEquals(0.0, winPercent(null, -2), 0.0)
        assertEquals(0.0, winPercent(null, 0, whiteToMove = true), 0.0)
        assertEquals(100.0, winPercent(null, 0, whiteToMove = false), 0.0)
    }

    @Test fun zeroToMinus300IsBlunderForWhite() {
        assertEquals(Classification.BLUNDER, c(winDrop(winPercent(0, null), winPercent(-300, null), true)))
    }

    @Test fun blackPov() {
        // Black moves and the eval goes 0 -> +300 for White: a blunder for Black.
        assertEquals(Classification.BLUNDER, c(winDrop(winPercent(0, null), winPercent(300, null), false)))
        // Black improving 0 -> -300 is a negative drop.
        assertEquals(Classification.GOOD, c(winDrop(winPercent(0, null), winPercent(-300, null), false)))
    }

    @Test fun winningPositionBarelyMoves() {
        assertEquals(Classification.GOOD, c(winDrop(winPercent(900, null), winPercent(700, null), true)))
    }

    @Test fun missedMateIsBlunder() {
        assertEquals(Classification.BLUNDER, c(winDrop(winPercent(null, 2), winPercent(100, null), true)))
        assertEquals(Classification.BLUNDER, c(winDrop(winPercent(null, -2), winPercent(-100, null), false)))
    }
}
