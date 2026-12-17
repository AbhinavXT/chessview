package com.abhinavxt.chessview.ui.viewmodel

import com.abhinavxt.chessview.data.database.LichessPuzzleDao
import com.abhinavxt.chessview.data.database.LichessPuzzleEntity
import com.abhinavxt.chessview.data.database.PuzzleDao
import com.abhinavxt.chessview.data.database.PuzzleEntity
import com.abhinavxt.chessview.data.database.PuzzleStats
import com.abhinavxt.chessview.data.database.ThemeRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ThreatDrillViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun puz(gameId: Long, fen: String, cause: String?) =
        PuzzleEntity(gameId, 10, fen, "g1h1", "BLUNDER", 30.0, "g1f1", "g1f1", "", 0, cause = cause)

    private class FakePuzzles(val rows: List<PuzzleEntity>) : PuzzleDao {
        override suspend fun mine(username: String) = rows
        override suspend fun due(now: Long, limit: Int, username: String) = TODO()
        override suspend fun dueReviews(now: Long, limit: Int, username: String) = TODO()
        override fun observeDueReviewCount(now: Long, username: String) = flowOf(0)
        override suspend fun forGame(gameId: Long) = TODO()
        override fun observeStats(now: Long, username: String) = emptyFlow<PuzzleStats>()
        override suspend fun recordResult(gameId: Long, ply: Int, failed: Int, result: String, now: Long, box: Int, dueAt: Long) = TODO()
        override suspend fun insertNew(puzzles: List<PuzzleEntity>) = TODO()
        override suspend fun updateContent(
            gameId: Long, ply: Int, fen: String, played: String, classification: String,
            winDrop: Double, solution: String, accepted: String, pv: String, kind: String?, phase: String?, cause: String?,
        ) = TODO()
        override suspend fun setReason(gameId: Long, ply: Int, reason: String?) = TODO()
        override suspend fun deleteStaleUnattempted(gameId: Long, keep: List<Int>) = TODO()
    }

    private class FakeLichess(val rows: List<LichessPuzzleEntity>) : LichessPuzzleDao {
        override suspend fun insertNew(p: List<LichessPuzzleEntity>) = TODO()
        override suspend fun count() = rows.size
        override suspend fun countUnattempted(theme: String) = TODO()
        override suspend fun dueReviews(now: Long, limit: Int) = TODO()
        override fun observeDueCount(now: Long) = flowOf(0)
        override suspend fun dueReviewsIn(theme: String, now: Long, limit: Int) = TODO()
        override suspend fun pickSet(lo: Int, hi: Int, n: Int) = TODO()
        override suspend fun pickNew(theme: String, lo: Int, hi: Int, exclude: List<String>) =
            rows.firstOrNull { it.attempts == 0 && " $theme " in it.themes && it.rating in lo..hi && it.id !in exclude }
        override fun observeAttempted() = flowOf(emptyList<ThemeRow>())
        override suspend fun byId(id: String) = rows.firstOrNull { it.id == id }
        override suspend fun recordResult(id: String, failed: Int, result: String, now: Long, box: Int, dueAt: Long) = TODO()
    }

    private val mate = "r3k3/8/8/8/8/8/5PPP/6K1 w - - 0 1"
    private val win = "4k3/8/1b6/8/3N4/8/8/6K1 w - - 0 1"
    private val quiet = "4k3/8/8/8/8/8/4P3/4K3 w - - 0 1"
    private val lichess = (1..12).map { LichessPuzzleEntity("L$it", "4k3/8/8/8/8/2n5/P7/2R3K1 w - - 0 1", "a2a3 c3e2", 1500, " fork hangingPiece ") }

    private fun vm(own: List<PuzzleEntity>, lich: List<LichessPuzzleEntity> = lichess) =
        ThreatDrillViewModel(FakePuzzles(own), FakeLichess(lich), MutableStateFlow("me"), { 1500 }, dispatcher)

    private fun ThreatDrillViewModel.begin(again: Boolean = false) { start(again); dispatcher.scheduler.advanceUntilIdle() }

    @Test fun sessionIsTenWithOwnFirstNewestGameFirst() {
        val v = vm(listOf(puz(1, mate, "IGNORED_THREAT"), puz(2, win, "LAST_MOVE_BLINDNESS"), puz(3, quiet, "IGNORED_THREAT"), puz(4, mate, "HUNG_PIECE")))
        v.begin()
        val items = v.ui.value.items
        assertFalse(v.ui.value.loading)
        assertEquals(10, items.size)
        assertEquals(listOf(true, true), items.take(2).map { it.own })
        assertEquals(win, items[0].fen); assertEquals(mate, items[1].fen) // game 2 before game 1; quiet and wrong cause skipped
        assertTrue(items.drop(2).none { it.own })
    }

    @Test fun ownItemsAreCappedAtSeven() {
        val fens = (1..9).map { "4k3/8/1b6/8/3N4/8/8/6K1 w - - 0 $it" } // distinct strings, same threat
        val v = vm(fens.mapIndexed { i, f -> puz(i + 1L, f, "IGNORED_THREAT") })
        v.begin()
        assertEquals(7, v.ui.value.items.count { it.own }); assertEquals(10, v.ui.value.items.size)
    }

    @Test fun firstTapDecidesAndNextAdvancesToTheEnd() {
        val v = vm(listOf(puz(1, mate, "IGNORED_THREAT")))
        v.begin()
        v.next() // nothing tapped yet: ignored
        assertEquals(0, v.ui.value.index)
        v.tap("h2")
        assertEquals(false, v.ui.value.correct)
        v.tap("a1") // a later correct tap does not change the verdict
        assertEquals(false, v.ui.value.correct); assertEquals(0, v.ui.value.score); assertEquals("h2", v.ui.value.tapped)
        v.next(); assertEquals(1, v.ui.value.index); assertNull(v.ui.value.tapped)
        v.tap("c3"); assertEquals(true, v.ui.value.correct); assertEquals(1, v.ui.value.score)
        repeat(9) { v.next(); if (it < 8) v.tap("e2") }
        assertTrue(v.ui.value.done)
    }

    @Test fun startIsIdempotentButAgainRebuilds() {
        val v = vm(emptyList())
        v.begin(); val first = v.ui.value
        v.tap("e4"); v.start(); dispatcher.scheduler.advanceUntilIdle()
        assertEquals(first.items, v.ui.value.items); assertEquals("e4", v.ui.value.tapped)
        v.begin(again = true)
        assertNull(v.ui.value.tapped)
    }

    @Test fun emptyWhenNothingAvailable() {
        val v = vm(emptyList(), emptyList())
        v.begin()
        assertTrue(v.ui.value.items.isEmpty()); assertFalse(v.ui.value.loading); assertNull(v.ui.value.item)
    }
}
