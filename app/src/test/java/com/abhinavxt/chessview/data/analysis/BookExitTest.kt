package com.abhinavxt.chessview.data.analysis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookExitTest {
    private val book = OpeningBook("epd\teco\tname\nA w - -\t\t\nB b - -\tB20\tSicilian Defense\nC w - -\tB90\tSicilian Defense: Najdorf Variation\nE w - -\t\t\n")
    private fun f(vararg e: String) = e.map { "$it 0 1" }

    @Test fun exitAtLastBookPositionWithDeepestName() {
        assertEquals(BookExit(3, "Sicilian Defense: Najdorf Variation"), bookExit(f("S w - -", "A w - -", "B b - -", "C w - -", "Z b - -"), book))
    }

    @Test fun unnamedTailKeepsEarlierName() {
        assertEquals(BookExit(3, "Sicilian Defense"), bookExit(f("S w - -", "A w - -", "B b - -", "E w - -", "Z b - -"), book))
    }

    @Test fun noBookMoveIsNull() { assertNull(bookExit(f("S w - -", "Z b - -"), book)) }

    @Test fun gamesCountIgnoresPunctuation() {
        val mine = listOf("Sicilian Defense Najdorf Variation Opocensky Variation", "Sicilian Defense Najdorf Variation", "French Defense")
        assertEquals(2, gamesInOpening("Sicilian Defense: Najdorf Variation", mine))
        assertEquals("12th", ordinal(12)); assertEquals("21st", ordinal(21)); assertEquals("3rd", ordinal(3))
    }
}
