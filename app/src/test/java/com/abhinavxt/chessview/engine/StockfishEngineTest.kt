package com.abhinavxt.chessview.engine

import java.io.IOException
import java.util.Collections
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

private const val START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
private const val BLACK_TO_MOVE = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1"

private class FakeProcess(
    private val script: (String, FakeProcess) -> Unit,
    private val throwOnClose: Boolean = false,
) : UciProcess {
    val out = Channel<String>(Channel.UNLIMITED)
    val commands: MutableList<String> = Collections.synchronizedList(mutableListOf())
    var destroyed = false
    var dead = false
    override val lines: Flow<String> = flow {
        for (l in out) emit(l)
        if (throwOnClose) throw IOException("Stream closed")
    }

    override fun send(command: String) {
        if (dead) throw IOException("dead")
        commands += command
        script(command, this)
    }

    override fun destroy() {
        destroyed = true
        out.close()
    }

    fun reply(vararg l: String) = l.forEach { out.trySend(it) }
}

/** Standard handshake replies plus [go] answering a `go` command. */
private fun script(go: (FakeProcess) -> Unit = { it.reply("bestmove e2e4") }, stop: (FakeProcess) -> Unit = {}) =
    { c: String, p: FakeProcess ->
        when {
            c == "uci" -> p.reply("id name Fake", "uciok")
            c == "isready" -> p.reply("readyok")
            c.startsWith("go") -> go(p)
            c == "stop" -> stop(p)
        }
    }

@OptIn(ExperimentalCoroutinesApi::class)
class StockfishEngineTest {
    private fun TestScope.engine(vararg procs: FakeProcess): Pair<StockfishEngine, MutableList<Int>> {
        val starts = mutableListOf<Int>()
        val queue = procs.toMutableList()
        val e = StockfishEngine({ starts += 1; queue.removeAt(0) }, StandardTestDispatcher(testScheduler))
        return e to starts
    }

    @Test
    fun handshakeThenSearch() = runTest {
        val p = FakeProcess(script({ it.reply("info depth 16 score cp 30 pv e2e4 e7e5", "bestmove e2e4 ponder e7e5") }))
        val (e, _) = engine(p)
        val r = e.analyse(START)
        assertEquals(
            listOf(
                "uci", "setoption name Threads value 2", "setoption name Hash value 64", "isready",
                "position fen $START", "go depth 16 movetime 3000",
            ),
            p.commands,
        )
        assertEquals(EngineEval(30, null, "e2e4", listOf("e2e4", "e7e5"), 16), r)
    }

    @Test
    fun blackToMoveScoreIsNegated() = runTest {
        val p = FakeProcess(script({ it.reply("info depth 10 score cp 50 pv e7e5", "bestmove e7e5") }))
        val r = engine(p).first.analyse(BLACK_TO_MOVE)
        assertEquals(-50, r.cpWhite)
        assertNull(r.mateWhite)
    }

    @Test
    fun blackMatedInThreeBecomesWhiteMatesInThree() = runTest {
        val p = FakeProcess(script({ it.reply("info depth 10 score mate -3 pv e7e5", "bestmove e7e5") }))
        val r = engine(p).first.analyse(BLACK_TO_MOVE)
        assertEquals(3, r.mateWhite)
        assertNull(r.cpWhite)
    }

    @Test
    fun onlyMultipvOneIsKept() = runTest {
        val p = FakeProcess(script({
            it.reply("info depth 10 multipv 1 score cp 10 pv e2e4", "info depth 10 multipv 2 score cp 99 pv d2d4", "bestmove e2e4")
        }))
        assertEquals(10, engine(p).first.analyse(START).cpWhite)
    }

    @Test
    fun bestMoveNoneGivesNullBestMove() = runTest {
        val p = FakeProcess(script({ it.reply("info depth 0 score mate 0", "bestmove (none)") }))
        val r = engine(p).first.analyse("7k/5KQ1/8/8/8/8/8/8 b - - 0 1")
        assertNull(r.bestMove)
        assertEquals(0, r.mateWhite)
    }

    @Test
    fun eofMidSearchCrashesThenNextCallRestarts() = runTest {
        val dying = FakeProcess(script({ it.out.close() }))
        val fresh = FakeProcess(script())
        val (e, starts) = engine(dying, fresh)
        try {
            e.analyse(START)
            fail("expected crash")
        } catch (_: EngineCrashedException) {
        }
        assertTrue(dying.destroyed)
        assertEquals("e2e4", e.analyse(START).bestMove)
        assertEquals(2, starts.size)
    }

    @Test
    fun criticalErrorIsACrash() = runTest {
        val p = FakeProcess(script({ it.reply("info string CRITICAL ERROR bad fen") }))
        try {
            engine(p).first.analyse(START)
            fail("expected crash")
        } catch (_: EngineCrashedException) {
        }
        assertTrue(p.destroyed)
    }

    @Test
    fun sendFailureIsACrash() = runTest {
        val p = FakeProcess(script({ it.dead = true; it.out.trySend("") }))
        val (e, _) = engine(p)
        try {
            e.analyse(START)
            fail("expected crash")
        } catch (_: EngineCrashedException) {
        }
    }

    @Test
    fun cancellationSendsStopAndKeepsEngineUsable() = runTest {
        var goes = 0
        val p = FakeProcess(script({ if (++goes == 2) it.reply("bestmove d2d4") }, stop = { it.reply("bestmove e2e4") }))
        val (e, starts) = engine(p)
        val job = launch { e.analyse(START) }
        runCurrent()
        job.cancel()
        advanceUntilIdle()
        assertEquals("stop", p.commands.last())
        assertTrue(!p.destroyed)
        assertEquals("d2d4", e.analyse(START).bestMove)
        assertEquals(1, starts.size)
    }

    @Test
    fun unresponsiveStopKillsProcess() = runTest {
        val p = FakeProcess(script({}))
        val (e, _) = engine(p)
        val job = launch { e.analyse(START) }
        runCurrent()
        job.cancel()
        advanceUntilIdle()
        assertTrue(p.destroyed)
    }

    @Test
    fun timeoutThrowsCrashAndKillsIfNoBestmove() = runTest {
        val p = FakeProcess(script({}))
        val (e, _) = engine(p)
        val d = async { runCatching { e.analyse(START, SearchLimits(1, 100)) } }
        advanceUntilIdle()
        assertTrue(d.await().exceptionOrNull() is EngineCrashedException)
        assertTrue(p.commands.contains("stop"))
        assertTrue(p.destroyed)
    }

    @Test
    fun concurrentCallsNeverInterleave() = runTest {
        val p = FakeProcess(script({ pr ->
            launch { delay(100); pr.reply("info depth 1 score cp 1 pv e2e4", "bestmove e2e4") }
        }))
        val (e, _) = engine(p)
        val a = async { e.analyse("fenA w - - 0 1") }
        val b = async { e.analyse("fenB w - - 0 1") }
        a.await(); b.await()
        val searches = p.commands.filter { it.startsWith("position") || it.startsWith("go") }
        assertEquals(listOf("position fen fenA w - - 0 1", "go depth 16 movetime 3000", "position fen fenB w - - 0 1", "go depth 16 movetime 3000"), searches)
    }

    @Test
    fun newGameSendsUcinewgameThenIsready() = runTest {
        val p = FakeProcess(script())
        engine(p).first.newGame()
        assertEquals(listOf("ucinewgame", "isready"), p.commands.takeLast(2))
    }

    @Test
    fun ioExceptionFromReadAfterKillDoesNotEscape() = runTest {
        val p = FakeProcess(script({}), throwOnClose = true)
        val (e, _) = engine(p)
        val job = launch { e.analyse(START) }
        runCurrent()
        job.cancel()
        advanceUntilIdle()
        assertTrue(p.destroyed)
    }

    @Test
    fun callersOwnTimeoutIsCancellationAndKeepsProcess() = runTest {
        val p = FakeProcess(script({}, stop = { it.reply("bestmove e2e4") }))
        val (e, _) = engine(p)
        val r = async { runCatching { withTimeout(500) { e.analyse(START) } } }
        advanceUntilIdle()
        assertTrue(r.await().exceptionOrNull() is kotlinx.coroutines.TimeoutCancellationException)
        assertTrue(!p.destroyed)
    }

    @Test
    fun cancellingNewGameDoesNotSendStop() = runTest {
        val p = FakeProcess(script())
        val (e, _) = engine(p)
        e.analyse(START)
        val job = launch { e.newGame() }
        runCurrent()
        job.cancel()
        advanceUntilIdle()
        assertTrue("stop" !in p.commands)
        assertTrue(!p.destroyed)
    }

    @Test
    fun noInfoGivesNullCp() = runTest {
        val p = FakeProcess(script({ it.reply("bestmove e2e4") }))
        assertNull(engine(p).first.analyse(START).cpWhite)
    }

    private val threeLines = { it: FakeProcess ->
        it.reply(
            "info depth 10 multipv 1 score cp 30 pv e2e4 e7e5",
            "info depth 10 multipv 2 score cp 20 pv d2d4 d7d5",
            "info depth 10 multipv 3 score mate 4 pv g1f3",
            "bestmove e2e4",
        )
    }

    @Test
    fun analyseLinesReturnsLinesBestFirstWhitePov() = runTest {
        val p = FakeProcess(script(threeLines))
        val r = engine(p).first.analyseLines(START, 3)
        assertEquals(listOf("e2e4", "d2d4", "g1f3"), r.map { it.bestMove })
        assertEquals(listOf(30, 20, null), r.map { it.cpWhite })
        assertEquals(4, r[2].mateWhite)
        assertEquals(listOf("d2d4", "d7d5"), r[1].pv)
        assertEquals(1, p.commands.count { it == "setoption name MultiPV value 3" })
        assertTrue(p.commands.indexOf("setoption name MultiPV value 3") < p.commands.indexOf("position fen $START"))
    }

    @Test
    fun analyseLinesNegatesForBlackToMove() = runTest {
        val p = FakeProcess(script(threeLines))
        val r = engine(p).first.analyseLines(BLACK_TO_MOVE, 3)
        assertEquals(listOf(-30, -20, null), r.map { it.cpWhite })
        assertEquals(-4, r[2].mateWhite)
    }

    @Test
    fun multiPvSentOnlyOnChangeAndRestoredForAnalyse() = runTest {
        val p = FakeProcess(script(threeLines))
        val e = engine(p).first
        e.analyseLines(START, 3)
        e.analyseLines(START, 3)
        e.analyse(START)
        e.analyse(START)
        val opts = p.commands.filter { it.startsWith("setoption name MultiPV") }
        assertEquals(listOf("setoption name MultiPV value 3", "setoption name MultiPV value 1"), opts)
    }

    @Test
    fun analyseLinesFewerLegalMovesReturnsWhatEngineReported() = runTest {
        val p = FakeProcess(script({ it.reply("info depth 5 multipv 1 score cp 5 pv a1a2", "bestmove a1a2") }))
        assertEquals(1, engine(p).first.analyseLines(START, 3).size)
    }

    @Test
    fun analyseLinesCrashMidSearchThrowsAndRestartResetsMultiPv() = runTest {
        val dying = FakeProcess(script({ it.out.close() }))
        val fresh = FakeProcess(script(threeLines))
        val e = engine(dying, fresh).first
        try {
            e.analyseLines(START, 3)
            fail("expected crash")
        } catch (_: EngineCrashedException) {
        }
        assertEquals(3, e.analyseLines(START, 3).size)
        assertTrue("setoption name MultiPV value 3" in fresh.commands)
    }

    @Test
    fun laterHigherDepthInfoOverwritesAndMissingMultipvIsOne() = runTest {
        val p = FakeProcess(script({
            it.reply(
                "info depth 5 multipv 1 score cp 5 pv a1a2",
                "info depth 6 score cp 9 pv a1a2",
                "info depth 6 multipv 1 score cp 11 lowerbound pv a1a2",
                "bestmove a1a2",
            )
        }))
        val r = engine(p).first.analyseLines(START, 1)
        assertEquals(9, r[0].cpWhite)
        assertEquals(6, r[0].depth)
    }

    @Test
    fun analyseLinesRejectsOutOfRangeN() = runTest {
        val e = engine(FakeProcess(script(threeLines))).first
        for (n in listOf(0, 257)) {
            try {
                e.analyseLines(START, n)
                fail("expected IllegalArgumentException for $n")
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    @Test
    fun onUpdateFiresOncePerDepthInOrderWithBothLinesWhitePov() = runTest {
        val p = FakeProcess(script({
            it.reply(
                "info depth 1 multipv 1 score cp 10 pv e7e5",
                "info depth 1 multipv 2 score cp 5 pv d7d5",
                "info depth 2 multipv 1 score cp 20 pv e7e5",
                "info depth 2 multipv 2 score cp 15 pv d7d5",
                "info depth 2 multipv 2 score cp 16 pv d7d5", // same depth again: no second update
                "bestmove e7e5",
            )
        }))
        val updates = mutableListOf<List<EngineEval>>()
        val r = engine(p).first.analyseLines(BLACK_TO_MOVE, 2, SearchLimits.EXPLORE) { updates += it }
        assertEquals(listOf(1, 2), updates.map { it[0].depth })
        assertEquals(listOf(2, 2), updates.map { it.size })
        assertEquals(listOf(-10, -5), updates[0].map { it.cpWhite })
        assertEquals(listOf(-20, -15), updates[1].map { it.cpWhite })
        assertEquals(2, r.size)
        assertTrue(p.commands.contains("go depth 22 movetime 8000"))
    }

    @Test
    fun noCallbackKeepsOldBehaviourAndFocusLimitsAreSent() = runTest {
        val p = FakeProcess(script({ it.reply("info depth 5 score cp 1 pv e2e4", "bestmove e2e4") }))
        assertEquals(1, engine(p).first.analyseLines(START, 1, SearchLimits.FOCUS).size)
        assertTrue(p.commands.contains("go depth 30 movetime 20000"))
    }

    @Test
    fun timeCapStopsAStreamingSearchThatNeverFinishes() = runTest {
        val p = FakeProcess(script({ it.reply("info depth 3 score cp 1 pv e2e4") }, stop = { it.reply("bestmove e2e4") }))
        val updates = mutableListOf<List<EngineEval>>()
        try {
            engine(p).first.analyseLines(START, 1, SearchLimits.EXPLORE) { updates += it }
            fail("expected timeout")
        } catch (_: EngineCrashedException) {
        }
        assertEquals(1, updates.size)
        assertEquals("stop", p.commands.last())
    }

    @Test
    fun cancelMidStreamThenNextSearchIsCleanWithNoStrayUpdates() = runTest {
        var goes = 0
        val p = FakeProcess(script({
            if (++goes == 1) it.reply("info depth 1 score cp 10 pv e2e4")
            else it.reply("info depth 1 score cp 99 pv d2d4", "bestmove d2d4")
        }, stop = { it.reply("info depth 2 score cp 11 pv e2e4", "bestmove e2e4") }))
        val (e, starts) = engine(p)
        val first = mutableListOf<List<EngineEval>>()
        val job = launch { e.analyseLines(START, 1, SearchLimits.EXPLORE) { first += it } }
        runCurrent()
        job.cancel()
        advanceUntilIdle()
        assertEquals(1, first.size) // the line emitted while stopping is drained, not delivered
        val second = mutableListOf<List<EngineEval>>()
        val r = e.analyseLines(START, 1, SearchLimits.EXPLORE) { second += it }
        assertEquals(1, second.size)
        assertEquals(99, second[0][0].cpWhite)
        assertEquals("d2d4", r[0].bestMove)
        assertEquals(1, starts.size)
    }

    @Test
    fun streamsWhenFewerLegalMovesThanN() = runTest {
        val p = FakeProcess(script({
            it.reply("info depth 1 multipv 1 score mate 1 pv h7h6", "info depth 2 multipv 1 score mate 1 pv h7h6", "bestmove h7h6")
        }))
        val updates = mutableListOf<List<EngineEval>>()
        engine(p).first.analyseLines(ONE_REPLY, 3) { updates += it }
        assertEquals(listOf(1, 2), updates.map { it[0].depth })
        assertEquals(listOf(1, 1), updates.map { it.size })
        assertEquals(-1, updates[0][0].mateWhite)
    }

    @Test
    fun throwingOnUpdateStopsSearchAndNextSearchIsClean() = runTest {
        var goes = 0
        val p = FakeProcess(script({
            if (++goes == 1) it.reply("info depth 1 score cp 10 pv e2e4")
            else it.reply("info depth 1 score cp 99 pv d2d4", "bestmove d2d4")
        }, stop = { it.reply("info depth 2 score cp 11 pv e2e4", "bestmove e2e4") }))
        val e = engine(p).first
        try {
            e.analyseLines(START, 1, SearchLimits.EXPLORE) { throw IllegalStateException("boom") }
            fail("expected exception")
        } catch (_: IllegalStateException) {
        }
        val r = e.analyse(START)
        assertEquals(99, r.cpWhite)
        assertEquals("d2d4", r.bestMove)
    }
}

// Black Ka8 is stalemated by Qb6, so h7h6 is the only legal move (h5 is blocked by the knight)
private const val ONE_REPLY = "k7/7p/1Q6/7N/8/8/8/7K b - - 0 1"
