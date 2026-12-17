package com.abhinavxt.chessview.data.puzzles

import com.abhinavxt.chessview.data.database.WoodpeckerCycleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WoodpeckerTest {
    private val ids = (1..50).joinToString(" ") { "p$it" }
    private fun c(n: Int, done: Int, ms: Long) = WoodpeckerCycleEntity(1, n, ids, 0, null, done, done, ms)

    @Test fun formatsMinutesAndSeconds() {
        assertEquals("18:20", mmss(1_100_000)); assertEquals("0:05", mmss(5_400))
    }

    @Test fun summaryShowsCurrentAndPreviousCycle() {
        assertNull(woodpeckerSummary(emptyList()))
        assertEquals("Cycle 1: 12/50 · 3:00", woodpeckerSummary(listOf(c(1, 12, 180_000))))
        assertEquals("Cycle 2: 41/50 · 18:20 (cycle 1: 32:05)", woodpeckerSummary(listOf(c(1, 50, 1_925_000), c(2, 41, 1_100_000))))
    }
}
