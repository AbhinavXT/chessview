package com.abhinavxt.chessview.ui.viewmodel

import com.abhinavxt.chessview.data.GameRepository
import com.abhinavxt.chessview.data.chesscom.ChessComApi
import com.abhinavxt.chessview.data.database.ExplorerRow
import com.abhinavxt.chessview.data.database.GameDao
import com.abhinavxt.chessview.data.insights.Side
import java.lang.reflect.Proxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class OpeningDrillViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private val pgn = "[Event \"x\"]\n\n1. e4 e5 2. Nf3 Nc6 *"

    /** A dao stub answering only the two explorer queries; the proxy sidesteps faking the whole interface. */
    private fun repo(): GameRepository {
        val dao = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(GameDao::class.java)) { _, m, args ->
            when (m.name) {
                "explorerPage" -> if (args[2] as Long == 0L) listOf(ExplorerRow(1, 1, pgn, "win")) else emptyList<ExplorerRow>()
                "observeSignature" -> flowOf("s")
                else -> error("unexpected ${m.name}")
            }
        } as GameDao
        val api = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(ChessComApi::class.java)) { _, m, _ -> error("unexpected ${m.name}") } as ChessComApi
        return GameRepository(api, dao)
    }

    private fun TestScope.vmAsBlack(): OpeningExplorerViewModel {
        val vm = OpeningExplorerViewModel(repo(), MutableStateFlow("me"), dispatcher, Random(1), replyDelayMs = 0)
        vm.setSide(Side.Black)
        backgroundScope.launch { vm.tree.collect { } }
        advanceUntilIdle()
        return vm
    }

    @Test fun blackStartsOnOpponentTurn() = runTest(dispatcher) {
        val vm = vmAsBlack()
        vm.startDrill(); advanceUntilIdle()
        assertEquals(listOf("e4"), vm.drill.value!!.path)
        assertFalse(vm.drill.value!!.over)
    }

    @Test fun showTwiceDoesNotPlayForTheOpponent() = runTest(dispatcher) {
        val vm = vmAsBlack()
        vm.startDrill(); advanceUntilIdle()
        vm.drillShow(); vm.drillShow()
        assertEquals(listOf("e4", "e5"), vm.drill.value!!.path)
        assertEquals(1, vm.drill.value!!.answered)
        advanceUntilIdle()
        assertEquals(listOf("e4", "e5", "Nf3"), vm.drill.value!!.path)
        vm.drillMove("e2e4") // not the player's move to make here: ignored
    }

    @Test fun firstAnswerDecidesTheCount() = runTest(dispatcher) {
        val vm = vmAsBlack()
        vm.startDrill(); advanceUntilIdle()
        vm.drillMove("a7a6")
        assertEquals("You have not played this here", vm.drill.value!!.feedback!!.text)
        vm.drillMove("e7e5")
        advanceUntilIdle()
        val d = vm.drill.value!!
        assertEquals(1, d.answered); assertEquals(0, d.correct)
        vm.drillMove("b8c6"); advanceUntilIdle()
        assertTrue(vm.drill.value!!.over)
        assertEquals(2, vm.drill.value!!.answered); assertEquals(1, vm.drill.value!!.correct)
    }
}
