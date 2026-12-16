package com.abhinavxt.chessview.ui.screens.review

import com.abhinavxt.chessview.chess.LineSource
import com.abhinavxt.chessview.chess.START_FEN
import com.abhinavxt.chessview.chess.Variation
import com.abhinavxt.chessview.chess.replay
import com.abhinavxt.chessview.data.analysis.RetryVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExploreLogicTest {
    private val plies = replay(START_FEN, listOf("e4", "e5", "Nf3"))

    @Test fun variationEncodingRoundTrips() {
        val v = Variation(2, listOf("g1f3", "b8c6"), 1, LineSource.ENGINE_PV)
        assertEquals(v, decodeVariation(v.encode()))
        assertNull(decodeVariation(null.encode()))
        assertNull(decodeVariation("garbage"))
        assertEquals(Variation(0, emptyList(), -1, LineSource.USER), decodeVariation(Variation(0, emptyList(), -1, LineSource.USER).encode()))
    }

    @Test fun gameMoveFollowsGameButRetryJudgesIt() {
        assertEquals(1 to null, reviewMove(plies, 0, null, false, "e2e4"))
        val (ply, v) = reviewMove(plies, 0, null, true, "e2e4")
        assertNull(ply)
        assertEquals(listOf("e2e4"), v?.ucis)
    }

    @Test fun otherMoveOpensLineAndIllegalIsIgnoredInRetry() {
        val (ply, v) = reviewMove(plies, 0, null, false, "d2d4")
        assertNull(ply)
        assertEquals(Variation(0, listOf("d2d4"), 0, LineSource.USER), v)
        assertNull(reviewMove(plies, 0, null, true, "e2e5").second)
    }

    @Test fun engineLineStartsAtFirstMoveAndIllegalIsRejected() {
        val v = lineVariation(null, 0, START_FEN, listOf("e2e4", "e7e5", "g1f3"))!!
        assertEquals(LineSource.ENGINE_PV, v.source)
        assertEquals(0, v.idx)
        assertEquals(3, v.ucis.size)
        assertNull(lineVariation(null, 0, START_FEN, listOf("e2e5")))
        // from inside a line, the new line continues after the shown move
        val user = Variation(0, listOf("e2e4"), 0, LineSource.USER)
        val w = lineVariation(user, 0, START_FEN, listOf("e7e5", "g1f3"))!!
        assertEquals(listOf("e2e4", "e7e5", "g1f3"), w.ucis)
        assertEquals(1, w.idx)
    }

    @Test fun titlesAndFooters() {
        assertEquals("Your line from 23. Rd3 · move 2 of 4", variationTitle(Variation(45, listOf("a", "b", "c", "d"), 1, LineSource.USER), "23. Rd3"))
        assertEquals("What 23. Rd3 allowed · 1 of 6", variationTitle(Variation(46, List(6) { "x" }, 0, LineSource.ENGINE_REFUTATION), "23. Rd3"))
        assertEquals("Best line from the start · start", variationTitle(Variation(0, listOf("e2e4"), -1, LineSource.ENGINE_BEST), null))
        assertEquals("Best line from 22… Nf6 · 3 of 8", variationTitle(Variation(44, List(8) { "x" }, 2, LineSource.ENGINE_BEST), "22… Nf6"))
        assertEquals("Depth 18", depthFooter(18, false))
        assertEquals("Depth 24…", depthFooter(24, true))
        assertEquals("Depth 28 · deep check", depthFooter(28, false))
    }

    @Test fun retryWording() {
        assertEquals("Correct! Bd4 is the best move.", retryText(RetryVerdict.BEST, "Bd4", "Bd4", null, null))
        assertEquals("Good too. Best was Nf5.", retryText(RetryVerdict.GOOD_TOO, "Nf5", "Bd4", null, null))
        assertEquals("Not quite: Bc5 is −2.1 after …Qxd4", retryText(RetryVerdict.WRONG, "Nf5", "Bc5", "−2.1", "Qxd4"))
        assertEquals("Checking…", retryText(null, null, "Bc5", null, null))
    }
}
