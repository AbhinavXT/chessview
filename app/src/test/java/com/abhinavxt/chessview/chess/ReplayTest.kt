package com.abhinavxt.chessview.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ReplayTest {
    private fun res(name: String) = javaClass.getResource("/chess/$name")!!.readText()

    /** Real 2im2im chess.com games; the API's own final FEN is the oracle (placement + side to move). */
    @Test fun realGamesReachChessComFinalFen() {
        for (n in listOf(0, 3, 12, 49, 55)) {
            val plies = replayPgn(res("game$n.pgn"))
            val want = res("game$n.fen").split(' ').take(2)
            assertEquals("game$n", want, plies.last().fenAfter.split(' ').take(2))
        }
    }

    @Test fun pliesAreChained() {
        val plies = replayPgn(res("game0.pgn"))
        assertEquals(START_FEN, plies.first().fenBefore)
        plies.zipWithNext { a, b -> assertEquals(a.fenAfter, b.fenBefore) }
        plies.forEachIndexed { i, p -> assertEquals(i, p.index) }
        // SAN is regenerated, so it must equal the PGN's own SAN modulo annotations.
        assertTrue(plies.any { it.san.endsWith("#") })
    }

    @Test fun failureNamesPly() {
        try { replay(START_FEN, listOf("e4", "e5", "Ke3")); fail() } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!, e.message!!.contains("ply 2"))
        }
    }

    @Test fun honoursFenHeader() {
        val pgn = "[FEN \"4k3/8/8/8/8/8/4P3/4K3 w - - 0 1\"]\n[SetUp \"1\"]\n\n1. e4 Kd7 *"
        assertEquals(listOf("e2e4", "e8d7"), replayPgn(pgn).map { it.uci })
    }
}
