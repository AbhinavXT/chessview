package com.abhinavxt.chessview.ui.viewmodel

import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.data.learn.DRILLS
import com.abhinavxt.chessview.data.learn.Drill
import com.abhinavxt.chessview.data.learn.DrillGoal
import com.abhinavxt.chessview.data.learn.DrillOutcome
import com.abhinavxt.chessview.data.learn.drillOutcome
import com.abhinavxt.chessview.engine.EngineEval
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class K10EdgeCasesTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private val whiteMated = "8/8/8/8/8/1k6/1q6/K7 w - - 0 1" // white to move, mated
    private val blackMated = "7k/6Q1/6K1/8/8/8/8/8 b - - 0 1" // black to move, mated
    private val stalemate = "7k/5Q2/6K1/8/8/8/8/8 b - - 0 1"
    private val kvk = "8/8/8/4k3/8/8/8/K7 w - - 0 1"
    private val kvkn = "8/8/8/4k3/8/8/8/KN6 b - - 0 1"
    private val rook = "8/8/8/4k3/8/8/8/K6R b - - 0 1"
    private val mid = "4k3/8/8/8/8/8/4P3/4K3 w - - 0 1"

    private fun d(goal: DrillGoal, max: Int = 10) = Drill("x", "x", mid, goal, max, "")

    @Test fun blackPlayerMatesWhiteIsGoal() =
        assertEquals(DrillOutcome.GOAL, drillOutcome(d(DrillGoal.WIN), whiteMated, 5, false, false, null))

    @Test fun blackPlayerMatedFails() =
        assertEquals(DrillOutcome.FAILED, drillOutcome(d(DrillGoal.WIN), blackMated, 5, false, false, null))

    @Test fun whitePlayerMatedFails() =
        assertEquals(DrillOutcome.FAILED, drillOutcome(d(DrillGoal.DRAW), whiteMated, 5, true, false, null))

    @Test fun mateOnLastAllowedPlyCounts() =
        assertEquals(DrillOutcome.GOAL, drillOutcome(d(DrillGoal.WIN, 10), blackMated, 10, true, false, null))

    @Test fun mateOneOverStillMateNotLimit() { // a mate is a mate whatever the ply count
        assertEquals(DrillOutcome.GOAL, drillOutcome(d(DrillGoal.WIN, 10), blackMated, 11, true, false, null))
    }

    @Test fun noMateOnePlyOverIsLimit() {
        assertNull(drillOutcome(d(DrillGoal.WIN, 10), mid, 9, true, false, 50.0))
        assertEquals(DrillOutcome.LIMIT, drillOutcome(d(DrillGoal.WIN, 10), mid, 10, true, false, 50.0))
        assertEquals(DrillOutcome.LIMIT, drillOutcome(d(DrillGoal.WIN, 10), mid, 11, true, false, 50.0))
    }

    @Test fun stalemateDrawIsGoalWinFails() {
        assertEquals(DrillOutcome.GOAL, drillOutcome(d(DrillGoal.DRAW), stalemate, 3, false, false, null))
        assertEquals(DrillOutcome.FAILED, drillOutcome(d(DrillGoal.WIN), stalemate, 3, true, false, null))
    }

    @Test fun insufficientMaterial() {
        assertEquals(DrillOutcome.GOAL, drillOutcome(d(DrillGoal.DRAW), kvk, 3, true, false, null))
        assertEquals(DrillOutcome.GOAL, drillOutcome(d(DrillGoal.DRAW), kvkn, 3, true, false, null))
        assertEquals(DrillOutcome.FAILED, drillOutcome(d(DrillGoal.WIN), kvk, 3, true, false, null))
        assertNull(drillOutcome(d(DrillGoal.DRAW), rook, 3, false, false, null)) // a rook is sufficient
    }

    @Test fun drawSurvivalThreshold() {
        assertEquals(DrillOutcome.GOAL, drillOutcome(d(DrillGoal.DRAW), mid, 10, true, false, 15.0))
        assertEquals(DrillOutcome.LIMIT, drillOutcome(d(DrillGoal.DRAW), mid, 10, true, false, 14.9))
        assertEquals(DrillOutcome.LIMIT, drillOutcome(d(DrillGoal.DRAW), mid, 10, true, false, null))
        assertNull(drillOutcome(d(DrillGoal.DRAW), mid, 9, true, false, 50.0))
    }

    @Test fun matedBeforeLimitInDrawFailsEvenWithHighWin() =
        assertEquals(DrillOutcome.FAILED, drillOutcome(d(DrillGoal.DRAW, 10), whiteMated, 10, true, false, 80.0))

    @Test fun underpromotionCountsAsPromotion() { // promoted flag is set from a 5-char uci of any piece
        assertEquals(DrillOutcome.GOAL, drillOutcome(d(DrillGoal.WIN), mid, 4, true, true, 95.0))
        assertNull(drillOutcome(d(DrillGoal.WIN), mid, 4, true, true, 89.9))
        assertNull(drillOutcome(d(DrillGoal.WIN), mid, 4, true, true, null))
        assertNull(drillOutcome(d(DrillGoal.DRAW), mid, 4, true, true, 95.0)) // promotion means nothing for DRAW
    }

    @Test fun drillCatalogueIsSound() {
        assertEquals(DRILLS.size, DRILLS.map { it.id }.toSet().size)
        for (dr in DRILLS) {
            val myWhite = dr.fen.split(' ')[1] == "w"
            assertEquals(dr.id, myWhite, Position.fromFen(dr.fen).whiteToMove)
            assertTrue(dr.id, dr.maxPlies > 0 && dr.title.isNotBlank() && dr.text.isNotBlank())
            assertNull(dr.id, drillOutcome(dr, dr.fen, 0, myWhite, false, null)) // not over at the start
        }
    }

    // ---- view model ----
    private val start = "4k3/8/4K3/4P3/8/8/8/8 w - - 0 1"
    private val afterKd6 = "4k3/8/3K4/4P3/8/8/8/8 b - - 1 1"
    private val drill = Drill("t", "t", start, DrillGoal.WIN, 20, "")
    private fun ev(cp: Int, best: String, vararg pv: String) = EngineEval(cp, null, best, pv.toList(), 20)
    private fun eval(fen: String) = if (fen == start) ev(700, "e6d6", "e6d6", "e8d8", "e5e6") else if (fen == afterKd6) ev(700, "e8d8", "e8d8", "e5e6") else ev(700, "e8d8", "e8d8")

    @Test fun illegalAndMalformedInputIgnored() = runTest(dispatcher) {
        val vm = DrillViewModel({ f, _, _ -> listOf(eval(f)) }, listOf(drill)); vm.open("t"); advanceUntilIdle()
        for (bad in listOf("a1a2", "e6e6", "e5e6", "e6d7x", "", "e6", "zz99", "e5e7q")) {
            vm.move(bad); advanceUntilIdle()
            val s = vm.state.value!!
            assertEquals(bad, 0, s.plies); assertEquals(bad, start, s.fen); assertFalse(bad, s.busy); assertNull(bad, s.feedback)
        }
        vm.move("e6d6"); advanceUntilIdle(); assertEquals(2, vm.state.value!!.plies) // still usable
    }

    @Test fun engineFailureOnOpenThenRetry() = runTest(dispatcher) {
        var fail = true
        val vm = DrillViewModel({ f, _, _ -> if (fail) throw IllegalStateException("boom") else listOf(eval(f)) }, listOf(drill))
        vm.open("t"); advanceUntilIdle()
        var s = vm.state.value!!
        assertTrue(s.error); assertFalse(s.busy); assertNull(s.eval)
        vm.move("e6d6"); advanceUntilIdle(); assertEquals(0, vm.state.value!!.plies) // no eval: input refused
        fail = false; vm.retryEngine(); advanceUntilIdle()
        s = vm.state.value!!
        assertFalse(s.error); assertFalse(s.busy); assertTrue(s.eval != null)
    }

    @Test fun engineFailureMidDrillLeavesPlayerToMoveAfterRetry() = runTest(dispatcher) {
        var fail = false
        val vm = DrillViewModel({ f, _, _ -> if (fail && f != start) throw IllegalStateException("boom") else listOf(eval(f)) }, listOf(drill))
        vm.open("t"); advanceUntilIdle()
        fail = true; vm.move("e6d6"); advanceUntilIdle()
        var s = vm.state.value!!
        assertTrue(s.error); assertFalse(s.busy)
        fail = false; vm.retryEngine(); advanceUntilIdle()
        s = vm.state.value!!
        assertFalse(s.error)
        // The player (white) must be the side to move again, otherwise they could move the engine's pieces.
        assertEquals("player to move after recovery", s.myWhite, Position.fromFen(s.fen).whiteToMove)
    }

    @Test fun restartResetsPositionAndPlies() = runTest(dispatcher) {
        val vm = DrillViewModel({ f, _, _ -> listOf(eval(f)) }, listOf(drill)); vm.open("t"); advanceUntilIdle()
        vm.move("e6d6"); advanceUntilIdle(); assertEquals(2, vm.state.value!!.plies)
        vm.restart(); advanceUntilIdle()
        val s = vm.state.value!!
        assertEquals(0, s.plies); assertEquals(start, s.fen); assertNull(s.outcome); assertNull(s.last); assertTrue(s.eval != null && !s.busy)
    }

    @Test fun doubleInputWhileEngineThinkingPlaysOnce() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val vm = DrillViewModel({ f, _, _ -> if (f == afterKd6) { calls++; gate.await() }; listOf(eval(f)) }, listOf(drill))
        vm.open("t"); advanceUntilIdle()
        vm.move("e6d6"); vm.move("e6d6"); vm.move("e6f6"); advanceUntilIdle()
        assertEquals(1, vm.state.value!!.plies); assertTrue(vm.state.value!!.busy)
        gate.complete(Unit); advanceUntilIdle()
        assertEquals(2, vm.state.value!!.plies); assertEquals(1, calls)
    }

    @Test fun restartWhileThinkingDiscardsStaleReply() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val vm = DrillViewModel({ f, _, _ -> if (f == afterKd6) gate.await(); listOf(eval(f)) }, listOf(drill))
        vm.open("t"); advanceUntilIdle()
        vm.move("e6d6"); advanceUntilIdle()
        vm.restart(); advanceUntilIdle(); gate.complete(Unit); advanceUntilIdle()
        val s = vm.state.value!!
        assertEquals(0, s.plies); assertEquals(start, s.fen)
    }
}
