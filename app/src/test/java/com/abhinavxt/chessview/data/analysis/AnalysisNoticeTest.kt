package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.ui.viewmodel.BatchProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AnalysisNoticeTest {
    @Test fun idleStopsService() = assertNull(analysisNotice(emptySet(), null))

    @Test fun finishedBatchStopsService() = assertNull(analysisNotice(emptySet(), BatchProgress(5, 5, null, finished = true)))

    @Test fun singleGameIsIndeterminate() {
        val n = analysisNotice(setOf(1L), null)!!
        assertEquals(0, n.total)
    }

    @Test fun batchShowsGameNumberAndProgress() {
        val n = analysisNotice(setOf(7L), BatchProgress(2, 20, 7L))!!
        assertEquals("Game 3 of 20", n.text)
        assertEquals(2 to 20, n.done to n.total)
    }

    @Test fun batchBetweenGamesStaysActive() = assertNotNull(analysisNotice(emptySet(), BatchProgress(0, 3, null)))

    @Test fun severalGamesText() = assertEquals("2 games", analysisNotice(setOf(1L, 2L), null)!!.text)
}
