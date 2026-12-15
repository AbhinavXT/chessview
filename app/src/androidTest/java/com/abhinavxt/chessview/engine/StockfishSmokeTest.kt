package com.abhinavxt.chessview.engine

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class StockfishSmokeTest {
    @Test
    fun startPositionGivesBestMove() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val engine = StockfishEngine(NativeUciProcessFactory(File(ctx.applicationInfo.nativeLibraryDir, "libstockfish.so")))
        try {
            val eval = runBlocking {
                withTimeout(10_000) {
                    engine.analyse("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", SearchLimits(depth = 8, maxMillis = 2_000))
                }
            }
            assertNotNull(eval.bestMove)
        } finally {
            engine.close()
        }
    }

    @Test
    fun startPositionMultiPvGivesThreeDistinctMoves() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val engine = StockfishEngine(NativeUciProcessFactory(File(ctx.applicationInfo.nativeLibraryDir, "libstockfish.so")))
        try {
            val lines = runBlocking {
                withTimeout(10_000) {
                    engine.analyseLines("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", 3, SearchLimits(depth = 8, maxMillis = 2_000))
                }
            }
            assertEquals(3, lines.mapNotNull { it.bestMove }.distinct().size)
        } finally {
            engine.close()
        }
    }
}
