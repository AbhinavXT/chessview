package com.abhinavxt.chessview.data.insights

import com.abhinavxt.chessview.data.chesscom.ChessComJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PgnParserTest {
    private val pgns = ChessComJson.parseMonth(
        checkNotNull(javaClass.getResource("/chesscom/month-2025-12.json")).readText(),
    ).map { checkNotNull(it.pgn) }

    @Test fun headersFromFixture() {
        val h = PgnParser.headers(pgns[0])
        assertEquals("2im2im", h["White"])
        assertEquals("alkha099", h["Black"])
        assertEquals("A00", h["ECO"])
        assertEquals("https://www.chess.com/openings/Grob-Opening-1...d5-2.h3-e5", h["ECOUrl"])
        assertEquals("2im2im won by resignation", h["Termination"])
        assertEquals("600", h["TimeControl"])
        assertEquals("1-0", h["Result"])
        assertEquals("2im2im won on time", PgnParser.headers(pgns[1])["Termination"])
    }

    @Test fun movesHaveNoClocksOrNumbers() {
        val p = PgnParser.parse(pgns[0])
        assertEquals(listOf("g4", "d5", "h3", "e5", "Nf3", "Qf6", "Nc3", "Qh4", "Nxh4"), p.sanMoves)
        assertEquals("A00", p.headers["ECO"])
    }

    @Test fun checksAndCastlingKept() {
        val m = PgnParser.parse(pgns[1]).sanMoves
        assertEquals(78, m.size)
        assertEquals("Bb4+", m[5])
        assertTrue(PgnParser.parse(pgns[2]).sanMoves.contains("O-O"))
        assertEquals("Bxb6", PgnParser.parse(pgns[2]).sanMoves.last())
    }

    @Test fun variationsNagsAndResultStripped() {
        val pgn = "[Event \"x\"]\n\n1. e4 e5 (1... c5 2. Nf3 (2. c3) d6) 2. Nf3 \$1 {a (b) c} Nc6 2... Nc6 1/2-1/2"
        assertEquals(listOf("e4", "e5", "Nf3", "Nc6", "Nc6"), PgnParser.parse(pgn).sanMoves)
    }

    @Test fun headerEscapesAndStop() {
        val pgn = "[White \"a\\\"b\\\\c\"]\n[Black \"x\"]\n\n1. e4 [Foo \"bar\"]"
        val h = PgnParser.headers(pgn)
        assertEquals("a\"b\\c", h["White"])
        assertEquals(2, h.size)
    }

    @Test fun emptyInput() {
        assertEquals(Pgn(emptyMap(), emptyList()), PgnParser.parse(""))
    }

    @Test fun backslashBeforeOtherCharactersIsKept() {
        assertEquals("C:\\path", PgnParser.headers("[Site \"C:\\path\"]")["Site"])
    }
}
