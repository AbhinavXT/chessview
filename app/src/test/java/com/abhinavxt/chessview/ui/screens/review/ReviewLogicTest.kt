package com.abhinavxt.chessview.ui.screens.review

import com.abhinavxt.chessview.data.analysis.Classification
import com.abhinavxt.chessview.data.analysis.GameSummary
import com.abhinavxt.chessview.data.analysis.Phase
import com.abhinavxt.chessview.data.analysis.SideSummary
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReviewLogicTest {
    @Test fun arrowsShowPlayedAndBetterOnlyForFlaggedMoves() {
        val both = listOf("a2a3" to ArrowKind.Played, "e2e4" to ArrowKind.Best)
        assertEquals(both, arrowsFor("a2a3", "e2e4", "d7d5", Classification.BLUNDER))
        assertEquals(both, arrowsFor("a2a3", "e2e4", "d7d5", Classification.MISTAKE))
        assertEquals(both, arrowsFor("a2a3", "e2e4", "d7d5", Classification.INACCURACY))
        assertEquals(listOf("d7d5" to ArrowKind.Best), arrowsFor("a2a3", "e2e4", "d7d5", Classification.GOOD))
        assertEquals(listOf("d7d5" to ArrowKind.Best), arrowsFor(null, null, "d7d5", null))
        assertEquals(listOf("a2a3" to ArrowKind.Played), arrowsFor("a2a3", null, null, Classification.BLUNDER))
        assertEquals(emptyList<Pair<String, ArrowKind>>(), arrowsFor(null, null, "", Classification.BEST))
    }

    @Test fun runProgressCountsOnlyRowsSearchedInThisRun() {
        fun row(ply: Int, c: String?) = PlyAnalysisEntity(1, ply, "", null, null, 0, null, null, "", 12, c)
        // Deeper run over a finished 4-ply game: old rows are classified (last position never), new ones are not.
        val old = listOf(row(0, "BEST"), row(1, "GOOD"), row(2, "BEST"), row(3, "BEST"), row(4, null))
        assertEquals(0, runProgress(old, 4))
        assertEquals(2, runProgress(listOf(row(0, null), row(1, null), row(2, "BEST"), row(3, "BEST"), row(4, null)), 4))
        assertEquals(0, runProgress(emptyList(), 4))
    }

    @Test fun countRowsInOrder() {
        val w = SideSummary(90.0, mapOf(Classification.BEST to 5, Classification.BLUNDER to 1), emptyMap())
        val b = SideSummary(80.0, mapOf(Classification.GOOD to 2), emptyMap())
        val rows = countRows(GameSummary(w, b, listOf(Phase.OPENING), emptyList()))
        assertEquals(Classification.entries.toList(), rows.map { it.first })
        assertEquals(
            listOf("BRILLIANT", "GREAT", "BEST", "EXCELLENT", "GOOD", "BOOK", "INACCURACY", "MISTAKE", "MISS", "BLUNDER"),
            rows.map { it.first.name },
        )
        assertEquals(Triple(Classification.BEST, 5, 0), rows[2])
        assertEquals(Triple(Classification.GOOD, 0, 2), rows[4])
        assertEquals(Triple(Classification.BLUNDER, 1, 0), rows[9])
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

    @Test fun scoreChangeIsAlwaysWhitePointOfView() {
        // White blunders: +1.0 -> -1.5
        assertEquals("+1.0 → −1.5", scoreChangeText(100, null, -150, null, whiteMoved = true))
        // Black blunders (8...b6): White's score goes -1.0 -> +1.5, shown the same way
        assertEquals("−1.0 → +1.5", scoreChangeText(-100, null, 150, null, whiteMoved = false))
        // mate scores stay White POV too
        assertEquals("+M3 → −M2", scoreChangeText(null, 3, null, -2, whiteMoved = true))
        assertEquals("−M3 → +M2", scoreChangeText(null, -3, null, 2, whiteMoved = false))
        // mate 0 is the side to move being mated: Black moved and mated White
        assertEquals("−1.0 → −#", scoreChangeText(-100, null, null, 0, whiteMoved = false))
    }

    @Test fun analysisEstimateFromPositionCount() {
        assertEquals("under a minute", analysisEstimate(46, false))
        assertEquals("about 3 min", analysisEstimate(46, true))
        assertEquals("about 10 min", analysisEstimate(150, true))
    }
}
