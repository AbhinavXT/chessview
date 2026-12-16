package com.abhinavxt.chessview.engine

import com.abhinavxt.chessview.chess.Position
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

data class EngineEval(
    val cpWhite: Int?,
    val mateWhite: Int?,
    val bestMove: String?,
    val pv: List<String>,
    val depth: Int,
    val second: EngineEval? = null, // runner-only: the second-best line when MultiPV > 1
)

data class SearchLimits(val depth: Int, val maxMillis: Long) {
    companion object {
        val REVIEW = SearchLimits(depth = 16, maxMillis = 3_000)
        val DEEP = SearchLimits(depth = 20, maxMillis = 6_000)
        val EXPLORE = SearchLimits(depth = 22, maxMillis = 8_000) // side-line positions in explore mode
        val FOCUS = SearchLimits(depth = 30, maxMillis = 20_000) // explicit "analyse deeper" on one position
    }
}

class EngineCrashedException(message: String) : IOException(message)

/** One shared engine process; every public call is serialised by [mutex] and runs on [dispatcher]. */
class StockfishEngine(
    private val factory: UciProcessFactory,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private var process: UciProcess? = null
    private var lines: Channel<String>? = null
    private var reader: Job? = null
    private var multiPv = 1 // last MultiPV value sent to the current process

    suspend fun analyse(fen: String, limits: SearchLimits = SearchLimits.REVIEW): EngineEval =
        mutex.withLock { withContext(dispatcher) { guarded(stopOnCancel = true) { search(it, fen, limits, 1).first() } } }

    /**
     * Top [n] moves (1..256), best first, White POV. Same serialisation, timeout and crash rules as [analyse].
     * Lines can differ by one depth when movetime stops the search early: callers must check [EngineEval.depth] per line.
     * [onUpdate], if given, is called on the engine dispatcher once per completed depth with the lines so far (White POV).
     * It must not block: its run time counts toward the search cap.
     */
    suspend fun analyseLines(
        fen: String,
        n: Int,
        limits: SearchLimits = SearchLimits.REVIEW,
        onUpdate: ((List<EngineEval>) -> Unit)? = null,
    ): List<EngineEval> {
        require(n in 1..256) { "n must be in 1..256" }
        return mutex.withLock { withContext(dispatcher) { guarded(stopOnCancel = true) { search(it, fen, limits, n, onUpdate) } } }
    }

    suspend fun newGame() {
        mutex.withLock {
            withContext(dispatcher) {
                guarded(stopOnCancel = false) {
                    it.send("ucinewgame")
                    it.send("isready")
                    withTimeoutOrNull(HANDSHAKE_MS) { waitFor { l -> l == "readyok" }; true }
                        ?: throw EngineCrashedException("timeout")
                }
            }
        }
    }

    fun close() {
        kill()
        scope.cancel()
    }

    /** Starts the process if needed, runs [block], and leaves a clean engine state on every failure. */
    private suspend fun <T> guarded(stopOnCancel: Boolean, block: suspend (UciProcess) -> T): T {
        bestSeen = false
        try {
            return block(ensureStarted())
        } catch (e: CancellationException) {
            // Only a caller's cancellation or timeout lands here; the engine's own timeouts throw EngineCrashedException.
            // bestmove already received: the engine is idle, so no stop/drain (it would wait STOP_MS, then kill).
            if (stopOnCancel && !bestSeen) withContext(NonCancellable) { stopAndDrain() }
            throw e
        } catch (e: IOException) {
            kill()
            throw e as? EngineCrashedException ?: EngineCrashedException("engine IO failed: ${e.message}")
        } catch (e: Throwable) {
            // e.g. a throwing onUpdate: the search is still running, so stop it before the next caller reads its lines
            if (!bestSeen) withContext(NonCancellable) { stopAndDrain() }
            throw e
        }
    }

    private suspend fun ensureStarted(): UciProcess {
        process?.let { return it }
        val p = factory.start()
        val ch = Channel<String>(Channel.UNLIMITED)
        process = p
        lines = ch
        reader = scope.launch {
            try {
                p.lines.collect { ch.trySend(it) }
            } catch (_: IOException) {
                // destroy() closes stdout under a blocked read: same as EOF
            } finally {
                ch.close()
            }
        }
        try {
            withTimeoutOrNull(HANDSHAKE_MS) {
                p.send("uci")
                waitFor { it == "uciok" }
                p.send("setoption name Threads value 2")
                p.send("setoption name Hash value 64")
                p.send("isready")
                waitFor { it == "readyok" }
                true
            } ?: throw EngineCrashedException("handshake timeout")
        } catch (e: Throwable) {
            kill()
            throw e
        }
        return p
    }

    private suspend fun search(p: UciProcess, fen: String, limits: SearchLimits, n: Int, onUpdate: ((List<EngineEval>) -> Unit)? = null): List<EngineEval> {
        if (n != multiPv) {
            p.send("setoption name MultiPV value $n")
            multiPv = n
        }
        p.send("position fen $fen")
        p.send("go depth ${limits.depth} movetime ${limits.maxMillis}")
        val last = HashMap<Int, UciInfo>() // latest info per multipv index
        var best: UciBestMove? = null
        var emittedDepth = 0
        val ctx = currentCoroutineContext()
        val lineCount = if (onUpdate == null) n else minOf(n, runCatching { Position.fromFen(fen).legalMoves().size }.getOrDefault(n))
        bestSeen = false
        val finished = withTimeoutOrNull(limits.maxMillis + SEARCH_GRACE_MS) {
            waitFor { line ->
                UciParser.parseInfo(line)?.let { info ->
                    val idx = info.multipv ?: 1
                    last[idx] = info
                    // The last line completing a depth means lines 1..lineCount are all at that depth.
                    if (onUpdate != null && idx == lineCount && info.depth > emittedDepth) {
                        emittedDepth = info.depth
                        ctx.ensureActive()
                        onUpdate((1..lineCount).mapNotNull { i -> last[i]?.let { toWhitePov(fen, it, it.pv.firstOrNull()) } })
                    }
                }
                best = UciParser.parseBestMove(line)
                bestSeen = best != null
                best != null
            }
            true
        }
        if (finished == null) {
            stopAndDrain()
            throw EngineCrashedException("timeout")
        }
        // Line 1 is always returned (as analyse() always did); further lines only if the engine reported them.
        return (1..n).mapNotNull { i ->
            val info = last[i]
            when {
                i == 1 -> toWhitePov(fen, info, best?.move)
                info != null -> toWhitePov(fen, info, info.pv.firstOrNull())
                else -> null
            }
        }
    }

    /** The only place scores change point of view: UCI reports for the side to move. */
    private fun toWhitePov(fen: String, info: UciInfo?, bestMove: String?): EngineEval {
        val sign = if (fen.split(' ').getOrNull(1) == "b") -1 else 1
        return EngineEval(
            cpWhite = info?.cp?.times(sign),
            mateWhite = info?.mate?.times(sign),
            bestMove = bestMove,
            pv = info?.pv.orEmpty(),
            depth = info?.depth ?: 0,
        )
    }

    /** Reads lines until [done] returns true; receiving from the channel is cancellable, unlike readLine. */
    private suspend fun waitFor(done: (String) -> Boolean) {
        val ch = lines ?: throw EngineCrashedException("engine not running")
        while (true) {
            val line = ch.receiveCatching().getOrNull() ?: throw EngineCrashedException("engine exited")
            if ("CRITICAL ERROR" in line) throw EngineCrashedException(line)
            if (done(line)) return
        }
    }

    private suspend fun stopAndDrain() {
        val p = process ?: return
        try {
            p.send("stop")
            withTimeout(STOP_MS) { waitFor { UciParser.parseBestMove(it) != null } }
        } catch (e: Exception) {
            kill() // unresponsive or dead: the next call starts a fresh process
        }
    }

    @Volatile private var bestSeen = false

    private fun kill() {
        process?.destroy()
        reader?.cancel()
        lines?.close()
        process = null
        lines = null
        reader = null
        multiPv = 1
    }

    private companion object {
        const val HANDSHAKE_MS = 5_000L
        const val SEARCH_GRACE_MS = 5_000L
        const val STOP_MS = 2_000L
    }
}
