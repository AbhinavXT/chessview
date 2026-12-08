package com.abhinavxt.chessview.ui.viewmodel

import com.abhinavxt.chessview.data.GameRepository
import com.abhinavxt.chessview.data.chesscom.ChessComApi
import com.abhinavxt.chessview.data.chesscom.ChessComGame
import com.abhinavxt.chessview.data.chesscom.Fetched
import com.abhinavxt.chessview.data.database.ArchiveEntity
import com.abhinavxt.chessview.data.database.GameDao
import com.abhinavxt.chessview.data.database.GameEntity
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GamesViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private class Api(val fail: Boolean) : ChessComApi {
        override suspend fun archiveUrls(username: String): List<String> = if (fail) throw IOException("offline") else emptyList()
        override suspend fun monthGames(archiveUrl: String, etag: String?): Fetched<List<ChessComGame>> = Fetched.NotModified
    }

    private class Dao : GameDao {
        override fun observeGames(): Flow<List<GameEntity>> = flowOf(emptyList())
        override fun observeCount(): Flow<Int> = flowOf(0)
        override suspend fun archives(): List<ArchiveEntity> = emptyList()
        override suspend fun insertGames(games: List<GameEntity>): List<Long> = emptyList()
        override suspend fun upsertArchive(archive: ArchiveEntity) {}
    }

    @Test fun importSucceedsWithZeroNew() {
        val vm = GamesViewModel(GameRepository(Api(false), Dao()), "me")
        vm.import()
        assertEquals(ImportUiState.Done(0), vm.importState.value)
        vm.messageShown()
        assertEquals(ImportUiState.Idle, vm.importState.value)
    }

    @Test fun ioFailureBecomesFailed() {
        val vm = GamesViewModel(GameRepository(Api(true), Dao()), "me")
        vm.import()
        assertTrue(vm.importState.value is ImportUiState.Failed)
    }
}
