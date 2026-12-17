package com.abhinavxt.chessview.ui.screens.review

import com.abhinavxt.chessview.data.analysis.Classification
import com.abhinavxt.chessview.data.analysis.Classification.BLUNDER
import com.abhinavxt.chessview.data.analysis.Classification.BRILLIANT
import com.abhinavxt.chessview.data.analysis.Classification.GOOD
import com.abhinavxt.chessview.data.analysis.Classification.MISTAKE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReviewNavTest {
    // move index: 0 W good, 1 B blunder, 2 W blunder, 3 B good, 4 W blunder, 5 B blunder
    private val c: List<Classification?> = listOf(GOOD, BLUNDER, BLUNDER, GOOD, BLUNDER, BLUNDER)

    @Test fun nextOfClassPerPlayerAndWrap() {
        assertEquals(3, nextOfClass(c, true, BLUNDER, 0))
        assertEquals(5, nextOfClass(c, true, BLUNDER, 3))
        assertEquals(3, nextOfClass(c, true, BLUNDER, 5)) // wraps
        assertEquals(2, nextOfClass(c, false, BLUNDER, 0))
        assertNull(nextOfClass(c, true, MISTAKE, 0))
    }

    @Test fun indexInClass() {
        assertEquals(2 to 2, indexInClass(c, true, BLUNDER, 5))
        assertEquals(1 to 2, indexInClass(c, true, BLUNDER, 3))
        assertNull(indexInClass(c, true, BLUNDER, 2))
    }

    @Test fun keyMomentsFilterAndBookExit() {
        val k = listOf(GOOD, BRILLIANT, MISTAKE, null, BLUNDER)
        assertEquals(listOf(3, 5), keyMoments(k, true, KeyFilter.Me, null))
        assertEquals(listOf(2), keyMoments(k, true, KeyFilter.Opponent, null))
        assertEquals(listOf(1, 2, 3, 5), keyMoments(k, true, KeyFilter.Both, 1))
        assertEquals(listOf(2), keyMoments(k, false, KeyFilter.Me, null))
    }

    @Test fun nextKeyEnds() {
        val l = listOf(2, 5, 9)
        assertEquals(5, nextKey(l, 2, 1)); assertEquals(2, nextKey(l, 5, -1))
        assertNull(nextKey(l, 9, 1)); assertNull(nextKey(l, 2, -1)); assertEquals(2, nextKey(l, 0, 1))
    }

    @Test fun bookLineLabelsBlackAndDropsCountWhenZero() {
        assertEquals("Book until 6… Nf6 · Sicilian Defense · your 12th game in this opening", bookLine(12, "Nf6", "Sicilian Defense", 12))
        assertEquals("Book until 3. Bb5", bookLine(5, "Bb5", null, 0))
    }

    @Test fun guessStopFindsFirstUnguessedFlaw() {
        val mine = { i: Int -> i % 2 == 0 && c[i] == BLUNDER } // only index 2 and 4 are mine and flawed
        assertEquals(2, guessStop(0, 4, mine, emptySet()))
        assertEquals(4, guessStop(0, 5, mine, setOf(2)))
        assertNull(guessStop(0, 6, mine, setOf(2, 4)))
        assertNull(guessStop(3, 4, mine, emptySet())) // range is half open
        assertEquals(4, guessStop(4, 5, mine, emptySet()))
    }

    @Test fun isMyRetryableForBothColours() {
        assertEquals(true, isMyRetryable(2, true, BLUNDER))
        assertEquals(false, isMyRetryable(1, true, BLUNDER))
        assertEquals(true, isMyRetryable(1, false, BLUNDER))
        assertEquals(false, isMyRetryable(2, false, BLUNDER))
        assertEquals(false, isMyRetryable(2, true, GOOD))
        assertEquals(false, isMyRetryable(2, true, null))
    }
}
