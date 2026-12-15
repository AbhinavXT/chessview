package com.abhinavxt.chessview.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UciParserTest {
    @Test
    fun infoWithCp() {
        val i = UciParser.parseInfo("info depth 12 seldepth 18 multipv 1 score cp -34 nodes 1000 nps 5 pv e7e5 g1f3 b8c6")!!
        assertEquals(-34, i.cp)
        assertNull(i.mate)
        assertEquals(12, i.depth)
        assertEquals(1, i.multipv)
        assertEquals(listOf("e7e5", "g1f3", "b8c6"), i.pv)
    }

    @Test
    fun infoWithMateAndNoMultipv() {
        val i = UciParser.parseInfo("info depth 5 score mate -3 pv e2e4")!!
        assertEquals(-3, i.mate)
        assertNull(i.cp)
        assertNull(i.multipv)
    }

    @Test
    fun boundLinesAreIgnored() {
        assertNull(UciParser.parseInfo("info depth 5 score mate -3 upperbound pv e2e4"))
        assertNull(UciParser.parseInfo("info depth 5 score cp 20 lowerbound pv e2e4"))
    }

    @Test
    fun infoWithoutScoreOrNotInfoIsNull() {
        assertNull(UciParser.parseInfo("info string NNUE evaluation using nn.nnue"))
        assertNull(UciParser.parseInfo("info depth 3 currmove e2e4 currmovenumber 1"))
        assertNull(UciParser.parseInfo("readyok"))
    }

    @Test
    fun bestMove() {
        assertEquals("e2e4", UciParser.parseBestMove("bestmove e2e4 ponder e7e5")!!.move)
        assertNull(UciParser.parseBestMove("bestmove (none)")!!.move)
        assertNull(UciParser.parseBestMove("info depth 1"))
    }
}
