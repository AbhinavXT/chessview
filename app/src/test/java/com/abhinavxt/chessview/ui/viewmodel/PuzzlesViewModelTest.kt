package com.abhinavxt.chessview.ui.viewmodel

import com.abhinavxt.chessview.data.database.AnalysisDao
import com.abhinavxt.chessview.data.database.GameDao
import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.PuzzleDao
import com.abhinavxt.chessview.data.database.PuzzleEntity
import com.abhinavxt.chessview.chess.sqIndex
import com.abhinavxt.chessview.data.puzzles.Verdict
import java.lang.reflect.Proxy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PuzzlesViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
    private fun puzzle(ply: Int) = PuzzleEntity(
        1, ply, start, "a2a3", "BLUNDER", 30.0, "e2e4", "e2e4 d2d4", "e2e4 e7e5", 0,
    )

    private class Recorded(val ply: Int, val result: String, val box: Int)

    private class FakePuzzles(var rows: List<PuzzleEntity>) : PuzzleDao {
        val recorded = mutableListOf<Recorded>()
        override suspend fun due(now: Long, limit: Int, username: String) = rows.take(limit)
        override suspend fun mine(username: String) = rows
        override suspend fun forGame(gameId: Long) = TODO()
        override fun observeStats(now: Long, username: String) = emptyFlow<com.abhinavxt.chessview.data.database.PuzzleStats>()
        override suspend fun recordResult(gameId: Long, ply: Int, failed: Int, result: String, now: Long, box: Int, dueAt: Long) {
            recorded += Recorded(ply, result, box)
        }
        override suspend fun insertNew(puzzles: List<PuzzleEntity>) = TODO()
        override suspend fun updateContent(
            gameId: Long, ply: Int, fen: String, played: String, classification: String,
            winDrop: Double, solution: String, accepted: String, pv: String, kind: String?, phase: String?, cause: String?,
        ) = TODO()
        override suspend fun setReason(gameId: Long, ply: Int, reason: String?) = TODO()
        override suspend fun deleteStaleUnattempted(gameId: Long, keep: List<Int>) = TODO()
    }

    private val askedUnanalysed = mutableListOf<String>()

    private val games = object : GameDao {
        override fun observeGames(username: String): Flow<List<GameEntity>> = flowOf(emptyList())
        override suspend fun pgn(id: Long): String? = null
        override suspend fun explorerPage(username: String, white: Boolean, afterId: Long, limit: Int) = emptyList<com.abhinavxt.chessview.data.database.ExplorerRow>()
        override fun observeSignature(username: String): Flow<String> = flowOf("")
        override suspend fun unanalysed(username: String, limit: Int): List<GameEntity> { askedUnanalysed += username; return emptyList() }
        override suspend fun archives() = emptyList<com.abhinavxt.chessview.data.database.ArchiveEntity>()
        override suspend fun insertGames(games: List<GameEntity>) = TODO()
        override suspend fun upsertArchive(archive: com.abhinavxt.chessview.data.database.ArchiveEntity) = TODO()
        override suspend fun saveMonth(archive: com.abhinavxt.chessview.data.database.ArchiveEntity, games: List<GameEntity>) = TODO()
    }

    private fun vm(dao: FakePuzzles, claim: (String) -> Boolean = { false }, active: MutableStateFlow<String> = MutableStateFlow("me")): PuzzlesViewModel {
        val analysis = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(AnalysisDao::class.java)) { _, _, _ -> null } as AnalysisDao
        val host = AnalysisHost(analysis, { _, _ -> Result.success(Unit) }, CoroutineScope(Job()))
        return PuzzlesViewModel(dao, games, active, host, {}, claim, CoroutineScope(Job()), now = { 1_000L })
    }

    private fun PuzzlesViewModel.begin() {
        startSession(false); dispatcher.scheduler.runCurrent()
    }

    @Test fun backfillIsClaimedPerPlayerAndPendingFollowsTheActivePlayer() {
        val claimed = mutableSetOf<String>(); val active = MutableStateFlow("me")
        val vm = vm(FakePuzzles(emptyList()), { claimed.add(it) }, active)
        vm.onTabShown(); dispatcher.scheduler.runCurrent()
        active.value = "op"; dispatcher.scheduler.runCurrent()
        vm.onTabShown(); dispatcher.scheduler.runCurrent()
        assertEquals(setOf("me", "op"), claimed)
        assertEquals("op", askedUnanalysed.last())
        assertTrue("me" in askedUnanalysed)
    }

    @Test fun freeHintKeepsFirstTryButPieceHintCountsAsMissed() {
        val dao = FakePuzzles(listOf(puzzle(0)))
        val vm = vm(dao); vm.begin()
        vm.hint(); dispatcher.scheduler.runCurrent()
        assertEquals(1, vm.cursor.value.hints)
        assertTrue(vm.results.value.isEmpty())
        vm.hint(); dispatcher.scheduler.runCurrent()
        assertEquals(2, vm.cursor.value.hints)
        assertEquals(mapOf(0 to false), vm.results.value)
        assertEquals("Correct", vm.submit("e2e4").title) // later solve is practice only
        dispatcher.scheduler.runCurrent()
        assertEquals(1, dao.recorded.size)
        assertEquals("FAILED", dao.recorded[0].result)
        vm.hint(); vm.hint(); vm.hint() // capped at the square rung
        assertEquals(MAX_HINT, vm.cursor.value.hints)
        vm.next(); assertEquals(0, vm.cursor.value.hints)
    }

    @Test fun hintLadderTextAndSquares() {
        val s = PuzzleSession(1, listOf(puzzle(0)), emptyMap())
        assertEquals("Look for checks, captures and threats.", s.hint(0, 1)!!.text)
        assertEquals("Use your pawn.", s.hint(0, 2)!!.text)
        assertEquals(sqIndex("e2") to sqIndex("e2"), s.hint(0, 2)!!.highlight)
        assertEquals(sqIndex("e2") to sqIndex("e4"), s.hint(0, 3)!!.highlight)
        assertEquals(null, s.hint(0, 4))
    }

    @Test fun hintIdeaSpotsForkAndMate() {
        // Knight on e5 forks king g6 and queen c6 from d4... simple: Nc7+ forks Ke8 and Ra8.
        assertEquals("There's a fork.", hintIdea("r3k3/8/8/3N4/8/8/8/4K3 w - - 0 1", "d5c7", emptyList()))
        assertEquals("There's a forced mate.", hintIdea("6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1", "a1a8", emptyList()))
    }

    @Test fun firstAnswerRecordsOnceAndRetryDoesNot() {
        val dao = FakePuzzles(listOf(puzzle(0)))
        val vm = vm(dao); vm.begin()
        assertEquals(Verdict.WRONG, vm.answer(0, "h2h3").verdict)
        assertEquals(Verdict.CORRECT_BEST, vm.answer(0, "e2e4").verdict) // retry: practice only
        dispatcher.scheduler.runCurrent()
        assertEquals(1, dao.recorded.size)
        assertEquals("FAILED", dao.recorded[0].result)
        assertEquals(0, dao.recorded[0].box)
        assertEquals(mapOf(0 to false), vm.results.value)
    }

    @Test fun firstTrySolveMovesUpABox() {
        val dao = FakePuzzles(listOf(puzzle(0)))
        val vm = vm(dao); vm.begin()
        vm.answer(0, "d2d4"); dispatcher.scheduler.runCurrent()
        assertEquals("SOLVED", dao.recorded.single().result)
        assertEquals(1, dao.recorded.single().box)
    }

    @Test fun queueIsASnapshot() {
        val dao = FakePuzzles(listOf(puzzle(0), puzzle(2)))
        val vm = vm(dao); vm.begin()
        dao.rows = emptyList()
        vm.answer(0, "e2e4"); dispatcher.scheduler.runCurrent()
        assertEquals(listOf(0, 2), vm.session.value!!.puzzles.map { it.ply })
    }

    @Test fun openGameTargetsTheMoveAfterThePuzzlePosition() {
        val vm = vm(FakePuzzles(listOf(puzzle(4)))); vm.begin()
        assertEquals(5, vm.session.value!!.cards[0].gamePly)
    }

    @Test fun solutionIsLabelledAndCorrectShowsLine() {
        val vm = vm(FakePuzzles(listOf(puzzle(0)))); vm.begin()
        val s = vm.session.value!!
        assertEquals("Best move: e4", s.solution(0).title)
        assertEquals(true, s.solution(0).detail!!.startsWith("Line: e4"))
        assertEquals(true, s.outcome(0, "e2e4").detail!!.startsWith("Line: "))
    }

    @Test fun verdictMapping() {
        val vm = vm(FakePuzzles(listOf(puzzle(0)))); vm.begin()
        val s = vm.session.value!!
        assertEquals(Verdict.CORRECT_BEST, s.outcome(0, "e2e4").verdict)
        assertEquals(Verdict.CORRECT_OK, s.outcome(0, "d2d4").verdict)
        assertEquals(Verdict.PLAYED, s.outcome(0, "a2a3").verdict)
        assertEquals(Verdict.WRONG, s.outcome(0, "h2h3").verdict)
        assertTrue(s.outcome(0, "d2d4").correct)
        assertFalse(s.outcome(0, "a2a3").correct)
        assertEquals("Best was e4", s.outcome(0, "d2d4").detail)
    }
}
