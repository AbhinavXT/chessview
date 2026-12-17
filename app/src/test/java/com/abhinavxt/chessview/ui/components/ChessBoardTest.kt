package com.abhinavxt.chessview.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChessBoardTest {
    private val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

    @Test fun startPosition() {
        val c = parsePlacement(start)
        assertEquals(64, c.size)
        assertEquals('r', c[0])
        assertEquals('k', c[4])
        assertEquals('p', c[8])
        assertNull(c[16])
        assertEquals('P', c[48])
        assertEquals('K', c[60])
        assertEquals('R', c[63])
    }

    @Test fun sparsePosition() {
        val c = parsePlacement("8/5k2/8/8/3Q4/8/8/6K1 b - - 3 60")
        assertEquals(2, c.count { it != null && it.isLetter() } - 1)
        assertEquals('k', c[13])
        assertEquals('Q', c[35])
        assertEquals('K', c[62])
    }

    @Test fun junkGivesEmptyBoard() {
        val c = parsePlacement("")
        assertEquals(64, c.size)
        assertEquals(0, c.count { it != null })
    }

    @Test fun hiddenBoardDescription() {
        assertEquals("Pieces hidden.", describePosition(List(64) { null }))
    }

    @Test fun puzzleLabelIsNotFinal() {
        assertEquals(
            "Position. White: 1 king. Black: 1 king.",
            describePosition(parsePlacement("8/5k2/8/8/8/8/8/6K1 b - - 0 1"), "Position"),
        )
    }

    @Test fun description() {
        assertEquals(
            "Final position. White: 1 king, 1 queen. Black: 1 king.",
            describePosition(parsePlacement("8/5k2/8/8/3Q4/8/8/6K1 b - - 3 60")),
        )
    }
}
