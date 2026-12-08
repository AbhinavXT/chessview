package com.abhinavxt.chessview.ui.viewmodel

import com.abhinavxt.chessview.data.GameRepository
import com.abhinavxt.chessview.data.chesscom.ChessComApi
import com.abhinavxt.chessview.data.chesscom.ChessComGame
import com.abhinavxt.chessview.data.chesscom.Fetched
import com.abhinavxt.chessview.data.database.ArchiveEntity
import com.abhinavxt.chessview.data.database.GameDao
import com.abhinavxt.chessview.data.database.GameEntity
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GamesViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private class Api(val gate: CompletableDeferred<Unit>? = null, val fail: Boolean = false) : ChessComApi {
        var calls = 0
        override suspend fun archiveUrls(username: String): List<String> {
            calls++
            gate?.await()
            if (fail) throw IOException("offline")
            return emptyList()
        }
        override suspend fun monthGames(archiveUrl: String, etag: String?): Fetched<List<ChessComGame>> = Fetched.NotModified
    }

    private class Dao : GameDao {
        override fun observeGames(): Flow<List<GameEntity>> = flowOf(emptyList())
        override fun observeCount(): Flow<Int> = flowOf(0)
        override suspend fun archives(): List<ArchiveEntity> = emptyList()
        override suspend fun insertGames(games: List<GameEntity>): List<Long> = emptyList()
        override suspend fun upsertArchive(archive: ArchiveEntity) {}
    }

    private fun vm(api: Api) = GamesViewModel(GameRepository(api, Dao()), "me") {}

    @Test fun runningThenDone() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val vm = vm(Api(gate))
        vm.import()
        assertTrue(vm.importState.value is ImportUiState.Running)
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        assertEquals(ImportUiState.Done(0), vm.importState.value)
    }

    @Test fun secondImportWhileRunningIsIgnored() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val api = Api(gate)
        val vm = vm(api)
        vm.import()
        runCurrent()
        vm.import()
        gate.complete(Unit)
        runCurrent()
        assertEquals(1, api.calls)
    }

    @Test fun failureCarriesFriendlyMessage() = runTest(dispatcher) {
        val vm = vm(Api(fail = true))
        vm.import()
        runCurrent()
        assertEquals(ImportUiState.Failed(FAILURE_MESSAGE), vm.importState.value)
    }

    @Test fun messageShownResetsToIdle() = runTest(dispatcher) {
        val vm = vm(Api())
        vm.import()
        runCurrent()
        vm.messageShown()
        assertEquals(ImportUiState.Idle, vm.importState.value)
    }
}
