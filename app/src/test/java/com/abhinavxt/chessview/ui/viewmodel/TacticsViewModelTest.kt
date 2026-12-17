package com.abhinavxt.chessview.ui.viewmodel

import com.abhinavxt.chessview.data.database.LichessPuzzleDao
import com.abhinavxt.chessview.data.database.LichessPuzzleEntity
import com.abhinavxt.chessview.data.database.ThemeRow
import com.abhinavxt.chessview.data.database.WoodpeckerCycleEntity
import com.abhinavxt.chessview.data.database.WoodpeckerDao
import com.abhinavxt.chessview.data.puzzles.PuzzleRating
import com.abhinavxt.chessview.data.puzzles.idle
import com.abhinavxt.chessview.data.puzzles.update
import com.abhinavxt.chessview.data.puzzles.TacticsImportState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.random.Random

private const val DAY = 86_400_000L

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
        override fun observeDueCount(now: Long): Flow<Int> = flowOf(rows.count { it.failures > 0 && it.dueAt <= now })
        override suspend fun dueReviewsIn(theme: String, now: Long, limit: Int) =
            rows.filter { it.failures > 0 && it.dueAt <= now && " $theme " in it.themes }.take(limit)
        override suspend fun pickNew(theme: String, lo: Int, hi: Int, exclude: List<String>) =
            rows.firstOrNull { it.attempts == 0 && " $theme " in it.themes && it.rating in lo..hi && it.id !in exclude }
        override suspend fun pickSet(lo: Int, hi: Int, n: Int) = rows.filter { it.attempts == 0 && it.rating in lo..hi }.take(n)
        override fun observeAttempted(): Flow<List<ThemeRow>> = flowOf(attempted)
        override suspend fun byId(id: String) = rows.firstOrNull { it.id == id }
        override suspend fun recordResult(id: String, failed: Int, result: String, now: Long, box: Int, dueAt: Long) {
            recorded += Rec(id, failed, result, box)
        }
    }

    private class FakeWp(var cycles: MutableList<WoodpeckerCycleEntity> = mutableListOf()) : WoodpeckerDao {
        override suspend fun latest() = cycles.maxWithOrNull(compareBy({ it.setId }, { it.cycle }))
        override suspend fun insert(cycle: WoodpeckerCycleEntity) { cycles += cycle }
        override suspend fun update(cycle: WoodpeckerCycleEntity) { cycles.replaceAll { if (it.setId == cycle.setId && it.cycle == cycle.cycle) cycle else it } }
        override fun observeLatestSet(): Flow<List<WoodpeckerCycleEntity>> = flowOf(cycles)
        override fun observeSet(setId: Long): Flow<List<WoodpeckerCycleEntity>> = flowOf(cycles.filter { it.setId == setId })
    }

    private val wpRows = listOf("W1", "W2", "W3").map { line.copy(id = it) }
    private fun wpVm(dao: FakeDao, wp: FakeWp) = TacticsViewModel(dao, MutableStateFlow(TacticsImportState.Done), {}, { startRating }, { saved += it }, Random(1), now = { 1_000L + DAY * 100 }, replyDelayMs = 1, woodpeckerDao = wp)
    private fun TacticsViewModel.solveLine() { play("e7e5"); play("b8c6") }

    @Test fun woodpeckerBuildsSetResumesAndRepeatsTheSameIds() {
        val dao = FakeDao(wpRows); val wp = FakeWp()
        var v = wpVm(dao, wp)
        v.ensureStarted(null, TacticsMode.WOODPECKER); dispatcher.scheduler.advanceUntilIdle()
        assertEquals("W1 W2 W3", wp.cycles.single().puzzleIds)
        assertEquals("W1", v.ui.value.puzzleId)
        assertEquals(3, v.ui.value.puzzleOf)
        v.solveLine()
        assertEquals(1, wp.cycles.single().done); assertEquals(1, wp.cycles.single().solved)
        // leave and come back: resumes at the next puzzle, not the first
        v = wpVm(dao, wp)
        v.ensureStarted(null, TacticsMode.WOODPECKER); dispatcher.scheduler.advanceUntilIdle()
        assertEquals("W2", v.ui.value.puzzleId); assertEquals(2, v.ui.value.puzzleNo)
        v.showSolution(); dispatcher.scheduler.advanceUntilIdle(); v.next(); dispatcher.scheduler.advanceUntilIdle()
        assertEquals(2, wp.cycles.single().done); assertEquals(1, wp.cycles.single().solved)
        v.solveLine(); v.next(); dispatcher.scheduler.advanceUntilIdle()
        assertEquals(TPhase.COMPLETE, v.ui.value.phase)
        assertNotNull(wp.cycles.single().finishedAt)
        // the next cycle reuses the ids
        v = wpVm(dao, wp)
        v.ensureStarted(null, TacticsMode.WOODPECKER); dispatcher.scheduler.advanceUntilIdle()
        assertEquals(listOf(1, 2), wp.cycles.map { it.cycle })
        assertEquals("W1 W2 W3", wp.cycles[1].puzzleIds); assertEquals(0, wp.cycles[1].done)
        assertEquals("W1", v.ui.value.puzzleId)
    }

    @Test fun sanMoveIsJudgedLikeATapAndIllegalSanIsRejected() {
        val dao = FakeDao(listOf(line)); val v = vm(dao)
        v.begin("fork")
        assertEquals("1. e4", v.ui.value.history)
        assertEquals(false, v.vmSan("Qh5")) // not legal for Black
        assertEquals(TPhase.ASK, v.ui.value.phase)
        assertTrue(dao.recorded.isEmpty()) // not counted
        assertEquals(true, v.vmSan("e5"))
        assertEquals("1. e4 e5 2. Nf3", v.ui.value.history)
        v.vmSan("Nc6")
        assertEquals(TPhase.SOLVED, v.ui.value.phase)
        assertEquals("SOLVED", dao.recorded.single().result)
    }

    @Test fun peekCountsAsAMissAndALaterSolveStaysMissed() {
        val dao = FakeDao(listOf(line)); val v = vm(dao)
        v.begin("fork")
        v.peek(); dispatcher.scheduler.advanceUntilIdle()
        assertEquals("FAILED", dao.recorded.single().result)
        v.vmSan("e5"); v.vmSan("Nc6")
        assertEquals(false, v.ui.value.counted)
        assertEquals(1, dao.recorded.size)
    }

    private fun resolve(fen: String, typed: String): String? {
        val pos = com.abhinavxt.chessview.chess.Position.fromFen(fen)
        return sanCandidates(typed).firstNotNullOfOrNull { try { pos.sanToUci(it) } catch (_: IllegalArgumentException) { null } }
    }

    @Test fun forgivingSanInput() {
        val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        assertEquals("g1f3", resolve(start, " nf3 "))
        assertEquals("g1f3", resolve(start, "N f 3"))
        assertEquals(null, resolve(start, "xx9"))
        // b stays a pawn: bxc3 is the pawn capture, Bxc3 the bishop capture
        val f = "4k3/8/8/8/8/2n5/1P6/2B1K3 w - - 0 1"
        assertEquals("b2c3", resolve(f, "bxc3"))
        // a lower-case bishop letter is never promoted: with no b-pawn, "bxc3" is rejected
        assertEquals(null, resolve("4k3/8/8/8/8/2n5/8/2B1K3 w - - 0 1", "bxc3"))
        assertEquals("a1a8", resolve("7k/8/8/8/8/8/8/R3K3 w - - 0 1", "ra8"))
        val promo = "8/4P1k1/8/8/8/8/8/4K3 w - - 0 1"
        for (t in listOf("e8q", "e8Q", "e8=q", "e8=Q", "e8q+")) assertEquals(t, "e7e8q", resolve(promo, t))
        assertEquals("e7e8n", resolve(promo, "e8n"))
    }

    @Test fun retryAfterWrongAnswerDoesNotAdvanceTheCycleTwice() {
        val dao = FakeDao(wpRows); val wp = FakeWp()
        val v = wpVm(dao, wp)
        v.ensureStarted(null, TacticsMode.WOODPECKER); dispatcher.scheduler.advanceUntilIdle()
        v.play("g8f6") // wrong
        assertEquals(1, wp.cycles.single().done)
        v.tryAgain(); v.solveLine()
        assertEquals(1, wp.cycles.single().done); assertEquals(0, wp.cycles.single().solved)
    }

    @Test fun newSetStartsAtCycleOneWithFreshIds() {
        val dao = FakeDao(wpRows); val wp = FakeWp(mutableListOf(WoodpeckerCycleEntity(5, 3, "x y", 0, 9, 2, 2, 100)))
        wpVm(dao, wp).newWoodpeckerSet(); dispatcher.scheduler.advanceUntilIdle()
        val l = wp.cycles.maxWith(compareBy({ it.setId }, { it.cycle }))
        assertEquals(1, l.cycle); assertEquals("W1 W2 W3", l.puzzleIds); assertEquals(0, l.done)
    }

    private fun TacticsViewModel.vmSan(san: String) = submitSan(san).also { dispatcher.scheduler.advanceUntilIdle() }

    @Test fun woodpeckerWithNoUntriedPuzzlesIsEmpty() {
        val v = wpVm(FakeDao(emptyList()), FakeWp())
        v.ensureStarted(null, TacticsMode.WOODPECKER); dispatcher.scheduler.advanceUntilIdle()
        assertEquals(TPhase.EMPTY, v.ui.value.phase)
    }

    private var imports = 0
    private val saved = mutableListOf<PuzzleRating>()
    private var lastPlayed = 0L
    private var startRating = PuzzleRating()
    private fun vm(dao: FakeDao, random: Random = Random(1), state: TacticsImportState = TacticsImportState.Done, flow: MutableStateFlow<TacticsImportState> = MutableStateFlow(state), startImport: () -> Unit = { imports++ }) =
        TacticsViewModel(dao, flow, startImport, { startRating }, { saved += it }, random, now = { 1_000L + DAY * 100 }, replyDelayMs = 1, loadLastPlayed = { lastPlayed }, saveLastPlayed = { lastPlayed = it })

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

    @Test fun showSolutionEndsOnTheLinesFinalPositionWithSan() {
        val v = vm(FakeDao(listOf(line)))
        v.begin("fork")
        v.play("e7e5") // reveal from mid-line, not from the start
        v.showSolution(); dispatcher.scheduler.advanceUntilIdle()
        val expected = com.abhinavxt.chessview.data.puzzles.startFen(start, "e2e4").let { f ->
            listOf("e7e5", "g1f3", "b8c6").fold(f) { acc, m -> com.abhinavxt.chessview.chess.Position.fromFen(acc).play(m).fen }
        }
        assertEquals(expected, v.ui.value.fen)
        assertEquals("Nc6", v.ui.value.solution)
        assertEquals("Nf3 Nc6", sanLine(com.abhinavxt.chessview.data.puzzles.startFen(start, "e2e4").let { com.abhinavxt.chessview.chess.Position.fromFen(it).play("e7e5").fen }, listOf("g1f3", "b8c6")))
    }

    @Test fun intermediateCorrectMoveShowsCorrectBeforeReplyThenSolved() {
        val v = vm(FakeDao(listOf(line)))
        v.begin("fork")
        assertEquals(1, v.ui.value.puzzleNo)
        val seen = mutableListOf<TPhase>()
        val job = kotlinx.coroutines.CoroutineScope(dispatcher).launch { v.ui.collect { seen += it.phase } }
        v.play("e7e5"); v.play("b8c6")
        job.cancel()
        assertEquals(listOf(TPhase.ASK, TPhase.CORRECT, TPhase.ASK, TPhase.SOLVED), seen.fold(listOf<TPhase>()) { l, p -> if (l.lastOrNull() == p) l else l + p })
    }

    @Test fun dueReviewsComeBeforeNewPuzzles() {
        val due = mate.copy(attempts = 1, failures = 1, dueAt = 0)
        val v = vm(FakeDao(listOf(line, due)))
        v.begin()
        assertEquals("M1", v.ui.value.puzzleId)
        v.next(); dispatcher.scheduler.advanceUntilIdle()
        assertEquals("L1", v.ui.value.puzzleId) // the served review is not offered again
    }

    @Test fun reviewServesOnlyDueTriedPuzzlesThenEndsEmpty() {
        val due = mate.copy(attempts = 1, failures = 1, dueAt = 0)
        val dao = FakeDao(listOf(line, due)) // line is new and must never be served
        val v = vm(dao)
        v.ensureStarted(null, TacticsMode.REVIEW); dispatcher.scheduler.advanceUntilIdle()
        assertEquals("M1", v.ui.value.puzzleId)
        v.next(); dispatcher.scheduler.advanceUntilIdle()
        assertEquals(TPhase.EMPTY, v.ui.value.phase)
        assertEquals("No tactics reviews due", v.ui.value.title)
    }

    @Test fun reviewWithNothingDueIsEmptyAndNeverServesNewPuzzles() {
        val v = vm(FakeDao(listOf(line)))
        v.ensureStarted(null, TacticsMode.REVIEW); dispatcher.scheduler.advanceUntilIdle()
        assertEquals(TPhase.EMPTY, v.ui.value.phase)
        assertEquals("", v.ui.value.puzzleId)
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

    @Test fun exactRatingAfterFirstSolve() {
        val v = vm(FakeDao(listOf(line))); v.begin("fork")
        v.play("e7e5"); v.play("b8c6")
        assertEquals(1674.9501, saved.single().r, 0.001) // Glicko-1 from 1500/350 vs a 1500 puzzle
    }

    @Test fun idleTimeWidensRdBeforeTheResult() {
        startRating = PuzzleRating(1500.0, 100.0); lastPlayed = 1_000L // 100 days idle
        val v = vm(FakeDao(listOf(line))); v.begin("fork")
        v.play("e7e5"); v.play("b8c6")
        assertEquals(startRating.idle(100.0).update(1500, true), saved.single())
        assertTrue(saved.single().rd > startRating.update(1500, true).rd)
        assertEquals(1_000L + DAY * 100, lastPlayed)
    }

    @Test fun nextMidDelayPlaysNoMove() {
        val v = vm(FakeDao(listOf(line, mate))); v.begin("fork")
        v.submit("e7e5") // reply delay pending
        v.end()
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(TPhase.IDLE, v.ui.value.phase)
        assertEquals("", v.ui.value.fen)
    }

    @Test fun nextMidDelayDiscardsThePendingReply() {
        val v = vm(FakeDao(listOf(line, line.copy(id = "L2")))); v.begin("fork")
        v.submit("e7e5"); v.next()
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals("L2", v.ui.value.puzzleId)
        assertTrue("fresh puzzle position", !v.ui.value.fen.contains("5N2"))
    }

    @Test fun ensureStartedIsIdempotent() {
        val v = vm(FakeDao(listOf(line))); v.begin("fork")
        v.ensureStarted("fork"); dispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, imports)
        assertEquals(TPhase.ASK, v.ui.value.phase)
    }

    @Test fun promotionMoveInALine() {
        // opponent Ka2-b2ish: solver promotes a7a8q, which mates
        val promo = LichessPuzzleEntity("P1", "7k/P7/8/8/8/8/8/K1r5 b - - 0 1", "c1c2 a7a8q", 1500, " promotion ")
        val dao = FakeDao(listOf(promo)); val v = vm(dao); v.begin("promotion")
        assertEquals(TPhase.ASK, v.ui.value.phase)
        v.play("a7a8q")
        assertEquals(TPhase.SOLVED, v.ui.value.phase)
        assertEquals("SOLVED", dao.recorded.single().result)
    }

    @Test fun importErrorThenRetry() {
        val flow = MutableStateFlow<TacticsImportState>(TacticsImportState.Error("boom"))
        var calls = 0
        val v = vm(FakeDao(listOf(line)), flow = flow, startImport = { calls++; if (calls > 1) flow.value = TacticsImportState.Done })
        v.begin("fork")
        assertEquals(TPhase.EMPTY, v.ui.value.phase); assertTrue(v.ui.value.retryable)
        v.next(); dispatcher.scheduler.advanceUntilIdle()
        assertEquals(TPhase.ASK, v.ui.value.phase)
    }

    @Test fun themedReviewsMatchTheTheme() {
        val due = mate.copy(attempts = 1, failures = 1, dueAt = 0) // mateIn1, not fork
        val v = vm(FakeDao(listOf(due, line))); v.begin("fork")
        assertEquals("L1", v.ui.value.puzzleId)
    }

    @Test fun sessionEndsAfterTenWithSummaryAndAnotherTen() {
        val rows = (1..25).map { line.copy(id = "L$it") }
        val v = vm(FakeDao(rows)); v.begin("fork")
        repeat(10) { v.showSolution(); dispatcher.scheduler.advanceUntilIdle(); v.next(); dispatcher.scheduler.advanceUntilIdle() }
        assertEquals(TPhase.COMPLETE, v.ui.value.phase)
        assertEquals(0, v.ui.value.sessionSolved); assertEquals(10, v.ui.value.sessionMissed)
        v.another(); dispatcher.scheduler.advanceUntilIdle()
        assertEquals(TPhase.ASK, v.ui.value.phase)
    }
}
