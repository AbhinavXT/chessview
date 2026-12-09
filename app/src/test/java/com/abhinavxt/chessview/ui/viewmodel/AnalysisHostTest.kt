package com.abhinavxt.chessview.ui.viewmodel

import com.abhinavxt.chessview.data.database.AnalysisDao
import com.abhinavxt.chessview.data.database.GameEntity
import java.io.IOException
import java.lang.reflect.Proxy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalysisHostTest {
    private val dao = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(AnalysisDao::class.java)) { _, _, _ -> null } as AnalysisDao

    private fun game(id: Long = 1) = GameEntity(
        id = id, url = "u", pgn = "", endTime = 0, timeClass = "", timeControl = "", rules = "chess", rated = true,
        initialFen = "", finalFen = "", whiteUsername = "", whiteRating = 0, whiteResult = "", blackUsername = "",
        blackRating = 0, blackResult = "", whiteAccuracy = null, blackAccuracy = null, archiveUrl = "", importedAt = 0,
    )

    private fun host(run: suspend (GameEntity) -> Result<Unit>) =
        AnalysisHost(dao, run, CoroutineScope(Dispatchers.Unconfined + Job()))

    @Test fun secondStartWhileRunningIsIgnored() = runTest {
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val h = host { calls++; gate.await(); Result.success(Unit) }
        h.start(game()); h.start(game())
        assertEquals(1, calls)
        assertTrue(1L in h.running.value)
        gate.complete(Unit)
        assertTrue(h.running.value.isEmpty())
    }

    @Test fun failureResultBecomesError() = runTest {
        val h = host { Result.failure(IllegalStateException("nope")) }
        h.start(game())
        assertEquals("nope", h.errors.value[1L])
        assertFalse(1L in h.running.value)
    }

    @Test fun thrownExceptionIsCaughtAndRetryClearsError() = runTest {
        var fail = true
        val h = host { if (fail) throw IOException("engine missing") else Result.success(Unit) }
        h.start(game())
        assertEquals("engine missing", h.errors.value[1L])
        fail = false
        h.start(game())
        assertTrue(h.errors.value.isEmpty())
    }
}
