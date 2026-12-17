package com.abhinavxt.chessview.ui.viewmodel

import com.abhinavxt.chessview.data.learn.Drill
import com.abhinavxt.chessview.data.learn.DrillGoal
import com.abhinavxt.chessview.engine.EngineEval
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DrillViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private val start = "4k3/8/4K3/4P3/8/8/8/8 w - - 0 1"
    private val drill = Drill("t", "t", start, DrillGoal.WIN, 20, "")

    /** White-POV scores by position: the start is winning; after Kd6 still winning; after the pawn push it is a draw. */
    private fun vm() = DrillViewModel({ fen, _, _ ->
        listOf(
            when (fen) {
                start -> EngineEval(700, null, "e6d6", listOf("e6d6", "e8d8", "e5e6"), 20)
                "4k3/8/3K4/4P3/8/8/8/8 b - - 1 1" -> EngineEval(700, null, "e8d8", listOf("e8d8", "e5e6"), 20)
                else -> EngineEval(0, null, "e8d8", listOf("e8d8"), 20) // everything else: drawn
            },
        )
    }, listOf(drill))

    @Test fun goodMoveGetsAReply() = runTest(dispatcher) {
        val vm = vm(); vm.open("t"); advanceUntilIdle()
        assertEquals("e6d6", vm.state.value!!.eval!!.bestMove)
        vm.move("e6d6"); advanceUntilIdle()
        val s = vm.state.value!!
        assertEquals(2, s.plies); assertNull(s.feedback); assertNull(s.outcome)
        assertEquals("e5e6", s.eval!!.bestMove)
    }

    @Test fun slipWarnsThenTryAgainRestores() = runTest(dispatcher) {
        val vm = vm(); vm.open("t"); advanceUntilIdle()
        vm.move("e6f6"); advanceUntilIdle() // drawn afterwards
        assertEquals("That lets the win slip (now 0.0)", vm.state.value!!.feedback)
        vm.move("e6d6"); assertEquals(1, vm.state.value!!.plies) // input is blocked while warned
        vm.tryAgain()
        val s = vm.state.value!!
        assertEquals(start, s.fen); assertNull(s.feedback); assertTrue(s.eval != null && !s.busy)
    }

    @Test fun reopeningTheSameDrillKeepsAFinishedResult() = runTest(dispatcher) {
        val vm = DrillViewModel({ _, _, _ -> listOf(EngineEval(0, null, "e8d8", listOf("e8d8"), 20)) }, listOf(drill.copy(maxPlies = 1)))
        vm.open("t"); advanceUntilIdle()
        vm.move("e6d6"); advanceUntilIdle()
        val done = vm.state.value!!
        assertTrue(done.outcome != null)
        vm.open("t"); advanceUntilIdle() // what a rotation does
        assertEquals(done, vm.state.value)
    }

    @Test fun shortPvFallsBackToAFreshSearchForTheBestMove() = runTest(dispatcher) {
        val vm = DrillViewModel({ fen, _, _ ->
            listOf(if (fen == "4k3/8/3K4/4P3/8/8/8/8 b - - 1 1") EngineEval(700, null, "e8d8", listOf("e8d8"), 20) // pv of one move
            else EngineEval(700, null, "e5e6", listOf("e5e6", "e8d8"), 20))
        }, listOf(drill))
        vm.open("t"); advanceUntilIdle()
        vm.move("e6d6"); advanceUntilIdle()
        assertEquals("e5e6", vm.state.value!!.eval!!.bestMove)
    }

    @Test fun unusableEngineOutputTakesTheMoveBack() = runTest(dispatcher) {
        var broken = false
        val vm = DrillViewModel({ fen, _, _ ->
            listOf(if (broken && fen != start) EngineEval(700, null, null, emptyList(), 20) else EngineEval(700, null, "e6d6", listOf("e6d6", "e8d8"), 20))
        }, listOf(drill))
        vm.open("t"); advanceUntilIdle()
        broken = true; vm.move("e6d6"); advanceUntilIdle()
        val s = vm.state.value!!
        assertTrue(s.error); assertEquals(start, s.fen); assertTrue(!s.busy && s.eval != null)
        vm.retryEngine(); assertEquals(start, vm.state.value!!.fen); assertTrue(!vm.state.value!!.error)
    }

    @Test fun leaveCancelsTheSearchAndTakesTheMoveBack() = runTest(dispatcher) {
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val vm = DrillViewModel({ fen, _, _ -> if (fen != start) gate.await(); listOf(EngineEval(700, null, "e6d6", listOf("e6d6", "e8d8", "e5e6"), 20)) }, listOf(drill))
        vm.open("t"); advanceUntilIdle()
        vm.move("e6d6"); advanceUntilIdle()
        assertTrue(vm.state.value!!.busy)
        vm.leave(); gate.complete(Unit); advanceUntilIdle()
        val s = vm.state.value!!
        assertEquals(start, s.fen); assertTrue(!s.busy && s.eval != null)
    }
}
