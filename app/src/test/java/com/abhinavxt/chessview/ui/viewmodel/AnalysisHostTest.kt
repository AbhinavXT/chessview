package com.abhinavxt.chessview.ui.viewmodel

import com.abhinavxt.chessview.data.database.AnalysisDao
import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.engine.SearchLimits
import java.io.IOException
import java.lang.reflect.Proxy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalysisHostTest {
    private var completed = emptyList<Long>()
    private var daoFails = false
    private val dao = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(AnalysisDao::class.java)) { _, m, _ ->
        if (m.name == "completedGameIds") { if (daoFails) throw IllegalStateException("db gone"); completed } else null
    } as AnalysisDao

    private fun game(id: Long = 1) = GameEntity(
        id = id, url = "u", pgn = "", endTime = 0, timeClass = "", timeControl = "", rules = "chess", rated = true,
        initialFen = "", finalFen = "", whiteUsername = "", whiteRating = 0, whiteResult = "", blackUsername = "",
        blackRating = 0, blackResult = "", whiteAccuracy = null, blackAccuracy = null, archiveUrl = "", importedAt = 0,
    )

    private var limits = SearchLimits.REVIEW

    private fun host(run: suspend (GameEntity, SearchLimits) -> Result<Unit>) =
        AnalysisHost(dao, run, CoroutineScope(Dispatchers.Unconfined + Job()), { limits })

    @Test fun secondStartWhileRunningIsIgnored() = runTest {
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val h = host { g, _ -> calls++; gate.await(); Result.success(Unit) }
        h.start(game()); h.start(game())
        assertEquals(1, calls)
        assertTrue(1L in h.running.value)
        gate.complete(Unit)
        assertTrue(h.running.value.isEmpty())
    }

    @Test fun cancelAllStopsSingleGameAndBatch() = runTest {
        val h = host { _, _ -> CompletableDeferred<Unit>().await(); Result.success(Unit) }
        h.start(game(1))
        h.startBatch(listOf(game(2), game(3)))
        assertTrue(h.running.value.containsAll(setOf(1L, 2L)))
        h.cancelAll()
        assertTrue(h.running.value.isEmpty())
        assertNull(h.batch.value)
        assertNull(h.notice.first())
    }

    @Test fun cancelStopsOneGameAndCancellingABatchGameStopsTheBatch() = runTest {
        val h = host { _, _ -> CompletableDeferred<Unit>().await(); Result.success(Unit) }
        h.start(game(1))
        h.startBatch(listOf(game(2), game(3)))
        h.cancel(1)
        assertFalse(1L in h.running.value)
        assertTrue(2L in h.running.value)
        assertTrue(h.errors.value.isEmpty())
        h.cancel(2)
        assertTrue(h.running.value.isEmpty())
        assertNull(h.batch.value)
    }

    @Test fun failureResultBecomesError() = runTest {
        val h = host { g, _ -> Result.failure(IllegalStateException("nope")) }
        h.start(game())
        assertEquals("nope", h.errors.value[1L])
        assertFalse(1L in h.running.value)
    }

    @Test fun thrownExceptionIsCaughtAndRetryClearsError() = runTest {
        var fail = true
        val h = host { g, _ -> if (fail) throw IOException("engine missing") else Result.success(Unit) }
        h.start(game())
        assertEquals("engine missing", h.errors.value[1L])
        fail = false
        h.start(game())
        assertTrue(h.errors.value.isEmpty())
    }

    @Test fun batchRunsSequentiallyWithProgressAndSkipsCompleted() = runTest {
        completed = listOf(2L)
        val gates = HashMap<Long, CompletableDeferred<Unit>>()
        val order = mutableListOf<Long>()
        val h = host { g, _ -> order += g.id; gates.getOrPut(g.id) { CompletableDeferred() }.await(); Result.success(Unit) }
        h.startBatch(listOf(game(1), game(2), game(3)))
        h.startBatch(listOf(game(9))) // no-op while running
        assertEquals(BatchProgress(0, 3, 1L), h.batch.value)
        assertEquals(setOf(1L), h.running.value)
        gates.getValue(1).complete(Unit)
        assertEquals(BatchProgress(2, 3, 3L), h.batch.value)
        gates.getValue(3).complete(Unit)
        assertEquals(listOf(1L, 3L), order)
        assertEquals(BatchProgress(3, 3, null, finished = true), h.batch.value)
        assertTrue(h.running.value.isEmpty())
    }

    @Test fun cancelBatchStopsCurrentGameAndClearsProgress() = runTest {
        val order = mutableListOf<Long>()
        val h = host { g, _ -> order += g.id; CompletableDeferred<Unit>().await(); Result.success(Unit) }
        h.startBatch(listOf(game(1), game(2)))
        h.cancelBatch()
        assertNull(h.batch.value)
        assertTrue(h.running.value.isEmpty())
        assertEquals(listOf(1L), order)
    }

    @Test fun daoFailureEndsBatchAndRecordsError() = runTest {
        daoFails = true
        val h = host { g, _ -> Result.success(Unit) }
        h.startBatch(listOf(game(1), game(2)))
        assertNull(h.batch.value)
        assertEquals("db gone", h.errors.value[1L])
    }

    @Test fun gameCompletedAfterBatchStartIsSkipped() = runTest {
        val order = mutableListOf<Long>()
        val h = host { g, _ -> order += g.id; if (g.id == 1L) completed = listOf(2L); Result.success(Unit) }
        h.startBatch(listOf(game(1), game(2), game(3)))
        assertEquals(listOf(1L, 3L), order)
    }

    @Test fun cancelRightAfterGameCompletesLeavesBatchNull() = runTest {
        val gate = CompletableDeferred<Unit>()
        val h = AnalysisHost(dao, { _, _ -> gate.await(); Result.success(Unit) }, CoroutineScope(StandardTestDispatcher(testScheduler) + Job()))
        h.startBatch(listOf(game(1), game(2)))
        advanceUntilIdle()
        gate.complete(Unit)
        h.cancelBatch()
        advanceUntilIdle()
        assertNull(h.batch.value)
        assertTrue(h.running.value.isEmpty())
    }

    @Test fun startAndBatchUseRequestedAndPreferredLimits() = runTest {
        val seen = mutableListOf<SearchLimits>()
        val h = host { _, l -> seen += l; Result.success(Unit) }
        h.start(game(1))
        h.start(game(2), SearchLimits.DEEP)
        limits = SearchLimits.DEEP
        h.start(game(3))
        h.startBatch(listOf(game(4)))
        assertEquals(listOf(SearchLimits.REVIEW, SearchLimits.DEEP, SearchLimits.DEEP, SearchLimits.DEEP), seen)
    }
}
