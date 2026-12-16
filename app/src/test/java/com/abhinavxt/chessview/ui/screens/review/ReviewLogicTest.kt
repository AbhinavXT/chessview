package com.abhinavxt.chessview.ui.screens.review

import com.abhinavxt.chessview.data.analysis.Classification
import com.abhinavxt.chessview.data.analysis.GameSummary
import com.abhinavxt.chessview.data.analysis.Phase
import com.abhinavxt.chessview.data.analysis.SideSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReviewLogicTest {
    @Test fun arrowColourFollowsLastMove() {
        assertEquals("e2e4" to ArrowKind.Best, arrowFor("e2e4", Classification.GOOD))
        assertEquals("e2e4" to ArrowKind.Best, arrowFor("e2e4", null))
        assertEquals("e2e4" to ArrowKind.Threat, arrowFor("e2e4", Classification.BLUNDER))
        assertEquals("e2e4" to ArrowKind.Threat, arrowFor("e2e4", Classification.MISTAKE))
        assertEquals("e2e4" to ArrowKind.Best, arrowFor("e2e4", Classification.INACCURACY))
        assertNull(arrowFor(null, Classification.BEST))
        assertNull(arrowFor("", Classification.BEST))
    }

    @Test fun countRowsInOrder() {
        val w = SideSummary(90.0, mapOf(Classification.BEST to 5, Classification.BLUNDER to 1), emptyMap())
        val b = SideSummary(80.0, mapOf(Classification.GOOD to 2), emptyMap())
        val rows = countRows(GameSummary(w, b, listOf(Phase.OPENING), emptyList()))
        assertEquals(Classification.entries.toList(), rows.map { it.first })
        assertEquals(Triple(Classification.BEST, 5, 0), rows[0])
        assertEquals(Triple(Classification.GOOD, 0, 2), rows[1])
        assertEquals(Triple(Classification.BLUNDER, 1, 0), rows[4])
    }

    @Test fun modeFromDepths() {
        assertNull(analysisMode(emptyList()))
        assertEquals("Quick" to 16, analysisMode(listOf(16, 16, 17, 16, 30)))
        assertEquals("Deep" to 20, analysisMode(listOf(20, 19, 20, 20, 12)))
    }

    @Test fun labels() {
        assertEquals("1. e4", moveLabel(0, "e4"))
        assertEquals("1… e5", moveLabel(1, "e5"))
        assertEquals("12… Qxb7", moveLabel(23, "Qxb7"))
    }
}
