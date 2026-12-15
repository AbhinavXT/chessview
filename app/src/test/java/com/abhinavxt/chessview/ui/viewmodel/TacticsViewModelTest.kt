package com.abhinavxt.chessview.ui.viewmodel

import com.abhinavxt.chessview.data.database.LichessPuzzleDao
import com.abhinavxt.chessview.data.database.LichessPuzzleEntity
import com.abhinavxt.chessview.data.database.ThemeRow
import com.abhinavxt.chessview.data.puzzles.PuzzleRating
import com.abhinavxt.chessview.data.puzzles.TacticsImportState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class TacticsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
    // opponent plays e4, solver (Black) e5, reply Nf3, solver Nc6
    private val line = LichessPuzzleEntity("L1", start, "e2e4 e7e5 g1f3 b8c6", 1500, " opening fork ")
    // opponent Kh8; solver mates with Ra8 (listed) or Re8 (alternative)
    private val mateFen = "6k1/5ppp/8/8/8/8/5PPP/R3R1K1 b - - 0 1"
    private val mate = LichessPuzzleEntity("M1", mateFen, "g8h8 a1a8", 1500, " mateIn1 backRankMate ")

    private class Rec(val id: String, val failed: Int, val result: String, val box: Int)

    private class FakeDao(var rows: List<LichessPuzzleEntity>, var attempted: List<ThemeRow> = emptyList()) : LichessPuzzleDao {
        val recorded = mutableListOf<Rec>()
        override suspend fun insertNew(p: List<LichessPuzzleEntity>) = TODO()
        override suspend fun count() = rows.size
        override suspend fun countUnattempted(theme: String) = TODO()
        override suspend fun dueReviews(now: Long, limit: Int) =
            rows.filter { it.failures > 0 && it.dueAt <= now }.take(limit)
        override suspend fun pickNew(theme: String, lo: Int, hi: Int, exclude: List<String>) =
            rows.firstOrNull { it.attempts == 0 && " $theme " in it.themes && it.rating in lo..hi && it.id !in exclude }
        override fun observeAttempted(): Flow<List<ThemeRow>> = flowOf(attempted)
        override suspend fun byId(id: String) = rows.firstOrNull { it.id == id }
        override suspend fun recordResult(id: String, failed: Int, result: String, now: Long, box: Int, dueAt: Long) {
            recorded += Rec(id, failed, result, box)
        }
    }

    private var imports = 0
    private val saved = mutableListOf<PuzzleRating>()
    private fun vm(dao: FakeDao, random: Random = Random(1), state: TacticsImportState = TacticsImportState.Done) =
        TacticsViewModel(dao, MutableStateFlow(state), { imports++ }, { PuzzleRating() }, { saved += it }, random, now = { 1_000L }, replyDelayMs = 1)

    private fun TacticsViewModel.begin(theme: String? = null) { ensureStarted(theme); dispatcher.scheduler.advanceUntilIdle() }
    private fun TacticsViewModel.play(uci: String) { submit(uci); dispatcher.scheduler.advanceUntilIdle() }

    @Test fun multiMoveLineIsSolvedAndRecordedOnce() {
        val dao = FakeDao(listOf(line)); val v = vm(dao)
        v.begin("fork")
        assertEquals(TPhase.ASK, v.ui.value.phase)
        assertTrue(v.ui.value.flipped) // Black solves
        assertEquals("Find the best move for Black", v.ui.value.prompt)
        assertEquals(null, v.ui.value.themes)
        v.play("e7e5")
        assertEquals(TPhase.ASK, v.ui.value.phase) // reply g1f3 auto-played, line goes on
        assertTrue("Nf3 on board", v.ui.value.fen.contains("5N2"))
        v.play("b8c6")
        assertEquals(TPhase.SOLVED, v.ui.value.phase)
        assertEquals("Fork", v.ui.value.themes) // opening is a meta tag, hidden
        assertEquals(1, dao.recorded.size)
        assertEquals("SOLVED", dao.recorded[0].result)
        assertEquals(1, dao.recorded[0].box)
    }

    @Test fun wrongMoveAtStepTwoFailsAndRetryDoesNotRecordAgain() {
        val dao = FakeDao(listOf(line)); val v = vm(dao)
        v.begin("fork")
        v.play("e7e5")
        v.play("g8f6") // wrong at the second solver move
        assertEquals(TPhase.WRONG, v.ui.value.phase)
        assertEquals(1, dao.recorded.size)
        assertEquals("FAILED", dao.recorded[0].result)
        v.tryAgain(); v.play("b8c6")
        assertEquals(TPhase.SOLVED, v.ui.value.phase)
        assertEquals(false, v.ui.value.counted)
        assertEquals(1, dao.recorded.size)
        assertEquals(1, saved.size) // rating moved once, on the first attempt only
        assertTrue(saved[0].r < 1500)
    }

    @Test fun anyCheckmateIsAccepted() {
        val dao = FakeDao(listOf(mate)); val v = vm(dao)
        v.begin("mateIn1")
        v.play("e1e8")
        assertEquals(TPhase.SOLVED, v.ui.value.phase)
        assertEquals("SOLVED", dao.recorded.single().result)
    }

    @Test fun replayedPuzzleIsNotRated() {
        val dao = FakeDao(listOf(line.copy(attempts = 1, failures = 1, lastResult = "FAILED"))); val v = vm(dao)
        v.begin()
        assertEquals("L1", v.ui.value.puzzleId) // a due review
        v.play("e7e5"); v.play("b8c6")
        assertEquals(1, dao.recorded.size)
        assertTrue(saved.isEmpty())
    }

    @Test fun showSolutionPlaysTheLineAndCountsAsFailure() {
        val dao = FakeDao(listOf(line)); val v = vm(dao)
        v.begin("fork")
        v.showSolution(); dispatcher.scheduler.advanceUntilIdle()
        assertEquals(TPhase.SHOWN, v.ui.value.phase)
        assertEquals("FAILED", dao.recorded.single().result)
        assertTrue(v.ui.value.fen.contains("2n")) // Nc6 played
    }

    @Test fun dueReviewsComeBeforeNewPuzzles() {
        val due = mate.copy(attempts = 1, failures = 1, dueAt = 0)
        val v = vm(FakeDao(listOf(line, due)))
        v.begin()
        assertEquals("M1", v.ui.value.puzzleId)
        v.next(); dispatcher.scheduler.advanceUntilIdle()
        assertEquals("L1", v.ui.value.puzzleId) // the served review is not offered again
    }

    @Test fun themeWeightingFavoursTheWeakTheme() {
        val a = line.copy(id = "F", themes = " fork ")
        val b = line.copy(id = "P", themes = " pin ")
        val attempted = listOf(ThemeRow(" fork ", 10, 10), ThemeRow(" pin ", 10, 0))
        val picks = (1..30).map {
            val v = vm(FakeDao(listOf(a, b), attempted), Random(it)); v.begin(); v.ui.value.puzzleId
        }
        assertTrue(picks.count { it == "F" } > picks.count { it == "P" })
    }

    @Test fun importIsTriggeredAndErrorShown() {
        val v = vm(FakeDao(emptyList()), state = TacticsImportState.Error("boom"))
        v.begin()
        assertEquals(1, imports)
        assertEquals(TPhase.EMPTY, v.ui.value.phase)
        assertEquals("boom", v.ui.value.title)
    }
}
