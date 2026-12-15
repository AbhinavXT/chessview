package com.abhinavxt.chessview.data.puzzles

import org.junit.Assert.assertEquals
import org.junit.Test

class LeitnerTest {
    private val day = 24L * 60 * 60 * 1000

    @Test fun solvedMovesUpAndCapsAtFour() {
        assertEquals(1 to 1000 + day, nextReview(0, true, 1000))
        assertEquals(2 to 1000 + 3 * day, nextReview(1, true, 1000))
        assertEquals(3 to 1000 + 7 * day, nextReview(2, true, 1000))
        assertEquals(4 to 1000 + 21 * day, nextReview(3, true, 1000))
        assertEquals(4 to 1000 + 21 * day, nextReview(4, true, 1000))
    }

    @Test fun failureResetsToBoxZeroDueNow() {
        assertEquals(0 to 1000L, nextReview(4, false, 1000))
        assertEquals(0 to 1000L, nextReview(0, false, 1000))
    }

    @Test fun outOfRangeBoxIsClamped() {
        assertEquals(4 to 1000 + 21 * day, nextReview(99, true, 1000))
        assertEquals(0 to 1000L, nextReview(-5, true, 1000))
    }
}
