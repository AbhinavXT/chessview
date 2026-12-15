package com.abhinavxt.chessview.ui.components

import com.abhinavxt.chessview.data.analysis.Classification
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EvalGraphTest {
    private fun row(ply: Int, fen: String, cp: Int?, mate: Int? = null) =
        PlyAnalysisEntity(1, ply, fen, null, null, cp, mate, null, "", 10, null)

    private val w = "8/8/8/8/8/8/8/K6k w - - 0 1"
    private val b = "8/8/8/8/8/8/8/K6k b - - 0 1"

    @Test fun seriesHasNullsForMissingRowsAndWhitePov() {
        val s = winSeries(listOf(row(0, w, 0), row(2, w, null, 3), row(9, w, 0)), 4)
        assertEquals(50f, s[0]!!, 0.01f)
        assertNull(s[1])
        assertEquals(100f, s[2]!!, 0.01f)
        assertNull(s[3])
    }

    @Test fun mateOnTheBoardForSideToMoveIsLossForThem() {
        assertEquals(100f, winSeries(listOf(row(0, b, null, 0)), 1)[0]!!, 0.01f)
    }

    @Test fun glyphs() {
        assertEquals("??", labelGlyph(Classification.BLUNDER))
        assertNull(labelGlyph(Classification.GOOD))
        assertNull(labelGlyph(null))
    }

    @Test fun plyAtClampsAndRounds() {
        assertEquals(0, plyAt(-5f, 100f, 11))
        assertEquals(10, plyAt(500f, 100f, 11))
        assertEquals(5, plyAt(50f, 100f, 11))
    }

    @Test fun bestLineIsSanAndTolerantOfJunk() {
        val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        assertEquals("e4 e5 Nf3", bestLine(start, "e2e4 e7e5 g1f3"))
        assertEquals("", bestLine(start, "e2e5"))
    }

    @Test fun plyAtDragClampsAtBothEdgesAndSinglePoint() {
        assertEquals(0, plyAt(-1000f, 300f, 40))
        assertEquals(39, plyAt(1000f, 300f, 40))
        assertEquals(0, plyAt(10f, 300f, 1))
        assertEquals(0, plyAt(10f, 0f, 5))
    }

    @Test fun markersAreMistakesAndBlundersAtTheResultingPosition() {
        val labels = listOf(Classification.BEST, Classification.MISTAKE, null, Classification.INACCURACY, Classification.BLUNDER)
        assertEquals(listOf(2 to Classification.MISTAKE, 5 to Classification.BLUNDER), markerPlies(labels))
        assertEquals(emptyList<Any>(), markerPlies(emptyList()))
    }
}
