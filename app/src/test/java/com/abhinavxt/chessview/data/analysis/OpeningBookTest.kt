package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.chess.START_FEN
import com.abhinavxt.chessview.chess.Position
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpeningBookTest {
    private val sample = "epd\teco\tname\nrnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3\tB00\tKing's Pawn Game\n\nbad line\n"

    @Test fun lookupIgnoresClocks() {
        val b = OpeningBook(sample)
        val fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"
        assertEquals(Opening("B00", "King's Pawn Game"), b.lookup(fen))
        assertTrue(b.isBook(fen.replace("0 1", "7 12")))
        assertNull(b.lookup(START_FEN))
        assertFalse(b.isBook(START_FEN))
    }

    @Test fun shippedAssetNamesTheSicilianAndNajdorf() {
        val b = OpeningBook(File("src/main/assets/openings.tsv").readText())
        fun after(vararg uci: String) = uci.fold(Position.START) { p, m -> p.play(m) }.fen
        assertEquals("Sicilian Defense", b.lookup(after("e2e4", "c7c5"))?.name)
        val najdorf = after("e2e4", "c7c5", "g1f3", "d7d6", "d2d4", "c5d4", "f3d4", "g8f6", "b1c3", "a7a6")
        assertEquals("Sicilian Defense: Najdorf Variation", b.lookup(najdorf)?.name)
    }

    @Test fun everyPositionAlongANamedLineIsBook() {
        val b = OpeningBook(File("src/main/assets/openings.tsv").readText())
        var p = Position.START
        for (m in "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 a7a6".split(' ')) {
            p = p.play(m)
            assertTrue(m, b.isBook(p.fen))
        }
        assertFalse(b.isBook(listOf("e2e4","h7h5","a2a4","a7a5").fold(Position.START) { p, m -> p.play(m) }.fen))
    }

    @Test fun unnamedRowIsBookWithoutName() {
        val b = OpeningBook("epd\teco\tname\nrnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3\t\t\n")
        val fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"
        assertTrue(b.isBook(fen)); assertNull(b.lookup(fen))
    }
}
