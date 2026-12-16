package com.abhinavxt.chessview.ui.components

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReviewComponentsTest {
    @Test fun barFractionFromCentipawns() {
        assertEquals(0.5f, evalBarFraction(0, null, true), 0.001f)
        assertEquals(0.5f, evalBarFraction(null, null, true), 0.001f)
        assert(evalBarFraction(300, null, true) > 0.5f)
        assert(evalBarFraction(-300, null, false) < 0.5f)
    }

    @Test fun barFractionForMateBothWays() {
        assertEquals(1f, evalBarFraction(null, 3, true), 0.001f)
        assertEquals(0f, evalBarFraction(null, -2, false), 0.001f)
        assertEquals(0f, evalBarFraction(null, 0, true), 0.001f) // White to move and mated
        assertEquals(1f, evalBarFraction(null, 0, false), 0.001f) // Black to move and mated
    }

    @Test fun arrowGeometryUnflipped() {
        val (from, to) = arrowGeometry("e2e4", false, 800f)!!
        assertEquals(Offset(450f, 650f), from)
        assertEquals(Offset(450f, 450f), to)
    }

    @Test fun arrowGeometryFlippedRotatesTheBoard() {
        val (from, to) = arrowGeometry("e2e4", true, 800f)!!
        assertEquals(Offset(350f, 150f), from)
        assertEquals(Offset(350f, 350f), to)
        // a1 sits top-right when flipped
        assertEquals(Offset(750f, 50f), arrowGeometry("a1h8", true, 800f)!!.first)
    }

    @Test fun arrowGeometryRejectsJunkAndPromotionKeepsFourChars() {
        assertNull(arrowGeometry("e2", false, 800f))
        assertNull(arrowGeometry("z2e4", false, 800f))
        assertNull(arrowGeometry("e2e2", false, 800f))
        assertEquals(Offset(450f, 50f), arrowGeometry("e7e8q", false, 800f)!!.second)
    }

    @Test fun stripIndexCountsNumberChips() {
        assertEquals(1, stripIndex(0))
        assertEquals(2, stripIndex(1))
        assertEquals(4, stripIndex(2))
        assertEquals(5, stripIndex(3))
        assertEquals(1 + 3 * 20, stripIndex(40))
    }

    @Test fun rowAndCentring() {
        assertEquals(0, rowOf(0)); assertEquals(0, rowOf(1)); assertEquals(1, rowOf(2)); assertEquals(3, rowOf(7))
        assertEquals(-300, centringOffset(700, 100))
        assertEquals(0, centringOffset(100, 100))
    }

    @Test fun centringDeltaMovesItemToMiddle() {
        assertEquals(250f, centringDelta(500, 100, 0, 600), 0.01f) // item centre 550, view centre 300
        assertEquals(-300f, centringDelta(0, 100, 0, 700), 0.01f)
        assertEquals(0f, centringDelta(250, 100, 0, 600), 0.01f)
    }
}
