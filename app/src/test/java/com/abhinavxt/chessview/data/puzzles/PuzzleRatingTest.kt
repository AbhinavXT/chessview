package com.abhinavxt.chessview.data.puzzles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PuzzleRatingTest {
    private val p = PuzzleRating(1500.0, 200.0)

    @Test fun winningAgainstHigherPuzzleGainsMore() {
        assertTrue(p.update(1900, true).r - p.r > p.update(1100, true).r - p.r)
        assertTrue(p.update(1500, true).r > p.r)
        assertTrue(p.update(1500, false).r < p.r)
    }

    @Test fun rdShrinksAndFloorsAtSixty() {
        assertTrue(p.update(1500, true).rd < p.rd)
        var x = p
        repeat(500) { x = x.update(1500, it % 2 == 0) }
        assertEquals(60.0, x.rd, 1e-9)
    }

    @Test fun idleGrowthCapsAt350() {
        assertTrue(p.idle(10.0).rd > p.rd)
        assertEquals(350.0, p.idle(100000.0).rd, 1e-9)
    }

    @Test fun provisionalUntilRdSettles() {
        assertTrue(PuzzleRating().provisional)
        assertTrue(!PuzzleRating(1500.0, 100.0).provisional)
        assertEquals(1500, PuzzleRating().display)
    }
}
