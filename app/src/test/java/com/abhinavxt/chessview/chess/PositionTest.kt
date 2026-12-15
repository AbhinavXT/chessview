package com.abhinavxt.chessview.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PositionTest {
    private fun perft(p: Position, depth: Int): Long =
        if (depth == 0) 1 else p.legalMoveObjs().sumOf { if (depth == 1) 1L else perft(p.apply(it), depth - 1) }

    private fun check(fen: String, vararg counts: Long) = counts.forEachIndexed { i, n ->
        assertEquals("perft ${i + 1} of $fen", n, perft(Position.fromFen(fen), i + 1))
    }

    @Test fun perftStart() = check(START_FEN, 20, 400, 8902, 197281)

    @Test fun perftKiwipete() =
        check("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1", 48, 2039, 97862)

    @Test fun perftPosition3() = check("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1", 14, 191, 2812, 43238)

    @Test fun perftPosition4() = check("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1", 6, 264, 9467)

    @Test fun perftPosition5() = check("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8", 44, 1486, 62379)

    @Test fun fenRoundTrip() {
        for (f in listOf(START_FEN, "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1", "rnbqkbnr/ppp1pppp/8/3pP3/8/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 3", "8/8/8/4k3/8/8/4K3/8 b - - 12 40")) {
            assertEquals(f, Position.fromFen(f).fen)
        }
    }

    @Test fun badFenRejected() {
        for (f in listOf("", "8/8/8 w - - 0 1", "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBN w KQkq - 0 1", "8/8/8/8/8/8/8/8 x - - 0 1")) {
            try { Position.fromFen(f); fail("accepted '$f'") } catch (_: IllegalArgumentException) {}
        }
    }

    @Test fun playUpdatesFen() {
        val p = Position.START.play("e2e4")
        assertEquals("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1", p.fen)
        assertTrue(p.legalMoves().contains("e7e5"))
        try { p.play("e2e4"); fail() } catch (_: IllegalArgumentException) {}
    }

    private fun san(fen: String, san: String) = Position.fromFen(fen).sanToUci(san)
    private fun uciSan(fen: String, uci: String) = Position.fromFen(fen).uciToSan(uci)

    @Test fun disambiguation() {
        val knights = "4k3/8/8/8/8/8/8/1N2KN2 w - - 0 1" // b1 and f1 both reach d2
        assertEquals("Nbd2", uciSan(knights, "b1d2"))
        assertEquals("Nfd2", uciSan(knights, "f1d2"))
        assertEquals("b1d2", san(knights, "Nbd2"))
        val rooks = "4k3/8/8/R7/8/8/8/R3K3 w - - 0 1" // same file: rank needed
        assertEquals("R1a3", uciSan(rooks, "a1a3"))
        assertEquals("R5a3", uciSan(rooks, "a5a3"))
        assertEquals("a1a3", san(rooks, "R1a3"))
        val queens = "6k1/8/8/8/8/Q1Q5/8/Q3K3 w - - 0 1" // all three reach b2
        assertEquals("Qa3b2", uciSan(queens, "a3b2"))
        assertEquals("Q1b2", uciSan(queens, "a1b2"))
        assertEquals("Qcb2", uciSan(queens, "c3b2"))
        assertEquals("a3b2", san(queens, "Qa3b2"))
    }

    @Test fun ambiguousSanThrows() {
        try { san("4k3/8/8/8/8/8/8/1N2KN2 w - - 0 1", "Nd2"); fail() } catch (_: IllegalArgumentException) {}
    }

    @Test fun promotionAndSuffixes() {
        val f = "3r4/4Pk2/8/8/8/8/8/4K3 w - - 0 1"
        assertEquals("e7e8q", san(f, "e8=Q"))
        assertEquals("exd8=N+", uciSan(f, "e7d8n"))
        assertEquals("e7d8n", san(f, "exd8=N+"))
        assertEquals("e8=Q+", uciSan(f, "e7e8q"))
        assertEquals("e8=Q#", uciSan("k7/4P3/1K6/8/8/8/8/8 w - - 0 1", "e7e8q"))
    }

    @Test fun mateSuffix() {
        val p = Position.START.play("f2f3").play("e7e5").play("g2g4").play("d8h4")
        assertTrue(p.isCheck())
        assertTrue(p.legalMoves().isEmpty())
        assertEquals("Qh4#", Position.START.play("f2f3").play("e7e5").play("g2g4").uciToSan("d8h4"))
    }

    @Test fun enPassant() {
        val f = "rnbqkbnr/ppp1pppp/8/8/3pP3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 3"
        assertEquals("d4e3", san(f, "dxe3"))
        assertEquals("dxe3", uciSan(f, "d4e3"))
        assertEquals("rnbqkbnr/ppp1pppp/8/8/8/4p3/PPPP1PPP/RNBQKBNR w KQkq - 0 4", Position.fromFen(f).play("d4e3").fen)
    }

    @Test fun castling() {
        val f = "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"
        assertEquals("e1g1", san(f, "O-O"))
        assertEquals("e1c1", san(f, "0-0-0"))
        assertEquals("O-O", uciSan(f, "e1g1"))
        assertEquals("r3k2r/8/8/8/8/8/8/R4RK1 b kq - 1 1", Position.fromFen(f).play("e1g1").fen)
        assertEquals("r3k2r/8/8/8/8/8/8/2KR3R b kq - 1 1", Position.fromFen(f).play("e1c1").fen)
        // not through check: black rook on f8 attacks f1
        val thru = "r4rk1/8/8/8/8/8/8/R3K2R w KQ - 0 1"
        assertFalse(Position.fromFen(thru).legalMoves().contains("e1g1"))
        assertTrue(Position.fromFen(thru).legalMoves().contains("e1c1"))
        // not out of check
        assertFalse(Position.fromFen("4r1k1/8/8/8/8/8/8/R3K2R w KQ - 0 1").legalMoves().any { it == "e1g1" || it == "e1c1" })
        // rights lost after rook moves
        val moved = Position.fromFen(f).play("h1h2").play("e8e7").play("h2h1").play("e7e8")
        assertFalse(moved.legalMoves().contains("e1g1"))
        assertTrue(moved.legalMoves().contains("e1c1"))
    }

    @Test fun annotationsTolerated() {
        assertEquals("e2e4", Position.START.sanToUci("e4!?"))
        assertEquals("g1f3", Position.START.sanToUci("Nf3+"))
    }

    @Test fun illegalSanThrows() {
        try { Position.START.sanToUci("e5"); fail() } catch (_: IllegalArgumentException) {}
    }

    @Test fun pieceAtAndAttackers() {
        val p = Position.START
        assertEquals('N', p.pieceAt("g1")); assertEquals('p', p.pieceAt("e7")); assertEquals(null, p.pieceAt("e4"))
        assertEquals(listOf("e2", "g1", "g2"), p.attackersOf("f3", true).sorted())
        assertEquals(emptyList<String>(), p.attackersOf("f3", false))
        assertEquals(listOf("e1"), p.attackersOf("d1", true))
    }

    @Test fun checkmateDetection() {
        assertTrue(Position.fromFen("rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3").isCheckmate())
        assertFalse(Position.START.isCheckmate())
        assertFalse(Position.fromFen("rnb1kbnr/pppp1ppp/8/4p3/7q/5P1P/PPPPP1P1/RNBQKBNR w KQkq - 1 3").isCheckmate()) // check, but g3 interposes
        assertFalse(Position.fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1").isCheckmate()) // stalemate
    }

    @Test fun attackersAgreeWithAttackedOnPerftPositions() {
        val fens = listOf(
            START_FEN,
            "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
            "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1",
            "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1",
            "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8",
        )
        for (fen in fens) {
            val root = Position.fromFen(fen)
            for (p in listOf(root) + root.legalMoveObjs().map { root.apply(it) }) {
                val k = (0..63).map { sqName(it) }.first { p.pieceAt(it) == if (p.whiteToMove) 'K' else 'k' }
                assertEquals(p.fen, p.isCheck(), p.attackersOf(k, !p.whiteToMove).isNotEmpty())
            }
        }
    }
}
