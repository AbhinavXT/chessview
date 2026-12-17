package com.abhinavxt.chessview.ui.viewmodel

import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.data.database.ArchiveEntity
import com.abhinavxt.chessview.data.database.ExplorerRow
import com.abhinavxt.chessview.data.database.GameDao
import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.OpeningCardDao
import com.abhinavxt.chessview.data.database.OpeningCardEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OpeningReviewViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private val after = Position.START.play("e2e4").play("e7e5").fen
    private fun card(box: Int = 1) = OpeningCardEntity("me", after, "e4 e5", "a2a3", "g1f3 b1c3", "MISTAKE", 9, 2, 0, box = box)

    private class Recorded(val failed: Int, val result: String, val box: Int, val dueAt: Long)

    private class FakeCards(val cards: List<OpeningCardEntity>) : OpeningCardDao {
        val recorded = mutableListOf<Recorded>()
        override suspend fun due(now: Long, username: String, limit: Int) = cards.take(limit)
        override fun observeDueCount(now: Long, username: String) = flowOf(cards.size)
        override suspend fun recordResult(username: String, fen: String, failed: Int, result: String, now: Long, box: Int, dueAt: Long) { recorded += Recorded(failed, result, box, dueAt) }
        override suspend fun insertNew(cards: List<OpeningCardEntity>) = TODO()
        override suspend fun updateContent(username: String, fen: String, path: String, played: String, accepted: String, classification: String, gameId: Long, ply: Int, endTime: Long) = TODO()
    }

    private val games = object : GameDao {
        val g = GameEntity(
            id = 9, url = "https://chess.com/g/9", pgn = "", endTime = 0, timeClass = "rapid", timeControl = "600", rules = "chess", rated = true,
            initialFen = "", finalFen = "", whiteUsername = "me", whiteRating = 0, whiteResult = "", blackUsername = "o", blackRating = 0, blackResult = "",
            whiteAccuracy = null, blackAccuracy = null, archiveUrl = "", importedAt = 0,
        )
        override fun observeGames(username: String): Flow<List<GameEntity>> = flowOf(listOf(g))
        override suspend fun pgn(id: Long): String? = null
        override suspend fun recent(username: String, n: Int) = emptyList<GameEntity>()
        override suspend fun explorerPage(username: String, white: Boolean, afterId: Long, limit: Int) = emptyList<ExplorerRow>()
        override suspend fun gamesBetween(username: String, white: Boolean, afterTime: Long, afterId: Long, beforeTime: Long, beforeId: Long, limit: Int) = emptyList<ExplorerRow>()
        override fun observeSignature(username: String): Flow<String> = flowOf("")
        override suspend fun unanalysed(username: String, limit: Int) = emptyList<GameEntity>()
        override suspend fun unanalysedSince(username: String, since: Long, importedFrom: Long, limit: Int) = emptyList<GameEntity>()
        override suspend fun archives() = emptyList<ArchiveEntity>()
        override suspend fun insertGames(games: List<GameEntity>) = TODO()
        override suspend fun upsertArchive(archive: ArchiveEntity) = TODO()
        override suspend fun saveMonth(archive: ArchiveEntity, games: List<GameEntity>) = TODO()
    }

    private fun vm(dao: FakeCards) = OpeningReviewViewModel(dao, games, MutableStateFlow("me"), now = { 1_000L })

    @Test fun leadInReplaysThePathThenAsks() {
        val vm = vm(FakeCards(listOf(card())))
        vm.ensureStarted(); dispatcher.scheduler.runCurrent()
        assertEquals(OPhase.LEAD_IN, vm.ui.value.phase)
        assertEquals(Position.START.play("e2e4").fen, vm.ui.value.fen) // first step shown at once
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(OPhase.ASK, vm.ui.value.phase)
        assertEquals(after, vm.ui.value.fen)
        assertEquals(listOf(Position.START.play("e2e4").fen, after), leadInFens("e4 e5", after))
        assertTrue(leadInFens("e4 e5", Position.START.fen).isEmpty()) // path that misses the card position falls back
    }

    @Test fun firstAnswerIsRecordedOnceAndAcceptedMovesFollowTheList() {
        val dao = FakeCards(listOf(card(box = 1)))
        val vm = vm(dao)
        vm.ensureStarted(); dispatcher.scheduler.advanceUntilIdle()
        vm.submit("a2a3"); dispatcher.scheduler.runCurrent() // my slip
        assertEquals(OPhase.WRONG, vm.ui.value.phase)
        vm.tryAgain(); vm.submit("b1c3"); vm.showSolution(); dispatcher.scheduler.runCurrent() // accepted but not first try: practice only
        assertEquals(OPhase.CORRECT, vm.ui.value.phase)
        assertEquals(1, dao.recorded.size)
        assertEquals("FAILED", dao.recorded[0].result); assertEquals(0, dao.recorded[0].box)
        assertEquals(0, vm.ui.value.solved)
        assertEquals("https://chess.com/g/9", vm.ui.value.gameUrl); assertEquals(3, vm.ui.value.gamePly)
    }

    @Test fun solvingFirstTryMovesUpABoxAndFinishes() {
        val dao = FakeCards(listOf(card(box = 1)))
        val vm = vm(dao)
        vm.ensureStarted(); dispatcher.scheduler.advanceUntilIdle()
        vm.submit("g1f3"); dispatcher.scheduler.runCurrent()
        assertEquals("SOLVED", dao.recorded.single().result); assertEquals(2, dao.recorded.single().box)
        vm.next()
        assertEquals(OPhase.DONE, vm.ui.value.phase); assertEquals(1, vm.ui.value.solved)
    }

    @Test fun nothingDueEndsAtOnce() {
        val vm = vm(FakeCards(emptyList()))
        vm.ensureStarted(); dispatcher.scheduler.advanceUntilIdle()
        assertEquals(OPhase.DONE, vm.ui.value.phase); assertEquals(0, vm.ui.value.total)
    }
}
