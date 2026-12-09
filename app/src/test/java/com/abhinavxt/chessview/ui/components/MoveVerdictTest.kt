package com.abhinavxt.chessview.ui.components

import com.abhinavxt.chessview.data.analysis.Classification
import org.junit.Assert.assertEquals
import org.junit.Test

class MoveVerdictTest {
    @Test fun pawnsFromMoversView() {
        assertEquals("+0.3", evalText(30, null, moverIsWhite = true, whiteToMove = true))
        assertEquals("−2.1", evalText(210, null, moverIsWhite = false, whiteToMove = true))
        assertEquals("+0.0", evalText(2, null, moverIsWhite = false, whiteToMove = false))
    }

    @Test fun mateScores() {
        assertEquals("+M3", evalText(null, 3, moverIsWhite = true, whiteToMove = true))
        assertEquals("−M2", evalText(null, 2, moverIsWhite = false, whiteToMove = true))
        assertEquals("+#", evalText(null, 0, moverIsWhite = true, whiteToMove = false))
    }

    @Test fun verdicts() {
        assertEquals("Nxe5 ?? Blunder · Better was Nxd4", verdictText("Nxe5", Classification.BLUNDER, "Nxd4"))
        assertEquals("e4 ★ Best move", verdictText("e4", Classification.BEST, null))
        assertEquals("d4 Good move", verdictText("d4", Classification.GOOD, "e4"))
    }
}
