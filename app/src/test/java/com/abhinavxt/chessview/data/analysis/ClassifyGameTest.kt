package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClassifyGameTest {
    /** One scored position: White-POV [cp], the engine's [best] move, the [pv] it expects, and the second line's [cp2]. */
    data class Ev(val cp: Int, val best: String, val pv: List<String> = emptyList(), val cp2: Int? = null)

    /** Rows for [moves] played from [start]; [evs] has one entry per position (moves + 1). */
    fun rows(start: String, moves: List<String>, evs: List<Ev>): List<PlyAnalysisEntity> {
        var pos = Position.fromFen(start)
        return evs.mapIndexed { i, e ->
            val fen = pos.fen
            val m = moves.getOrNull(i)
            if (m != null) pos = pos.play(m)
            PlyAnalysisEntity(1, i, fen, m, null, e.cp, null, e.best, e.pv.joinToString(" "), 12, null, e.cp2, null, null)
        }
    }

    private val startpos = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
    private val opening = listOf("e2e4", "e7e5", "g1f3", "b8c6")

    @Test fun bookChainIsBrokenByANonBookMove() {
        val r = rows(startpos, opening, List(5) { Ev(0, "a2a3") })
        val c = classifyGame(r) { it in setOf(1, 2, 3, 5) } // position 4 (after ...Nc6) is not book; 5 is, but the chain is gone
        assertEquals(listOf(Classification.BOOK, Classification.BOOK, Classification.BOOK, Classification.EXCELLENT, null), c)
    }

    @Test fun bookMoveThatLosesMaterialIsNotBook() {
        val r = rows(startpos, opening.take(2), listOf(Ev(0, "a2a3"), Ev(-300, "a7a6"), Ev(-300, "a7a6")))
        assertEquals(Classification.BLUNDER, classifyGame(r) { true }[0])
    }

    // White Bd3 takes h7 with check; after Kxh7 the bishop is gone but Ng5+ follows.
    private val greek = "5rk1/ppp2ppp/8/8/8/3B1N2/PPP2PPP/6K1 w - - 0 1"
    private val sac = listOf("d3h7")
    private val sacPv = listOf("g8h7", "f3g5")

    @Test fun pieceSacrificeThatIsBestIsBrilliant() {
        val r = rows(greek, sac, listOf(Ev(100, "d3h7"), Ev(100, "g8h7", sacPv)))
        assertEquals(Classification.BRILLIANT, classifyGame(r)[0])
    }

    @Test fun noBrilliantWhenAlreadyWinning() {
        val r = rows(greek, sac, listOf(Ev(1000, "d3h7"), Ev(1000, "g8h7", sacPv)))
        assertEquals(Classification.BEST, classifyGame(r)[0])
    }

    @Test fun noBrilliantForAHangingPieceBlunder() {
        val r = rows(greek, sac, listOf(Ev(100, "f3g5"), Ev(-300, "g8h7", sacPv)))
        assertEquals(Classification.BLUNDER, classifyGame(r)[0])
    }

    @Test fun noBrilliantForAWinningCapture() {
        val r = rows("4k3/8/8/3q4/8/4N3/8/4K3 w - - 0 1", listOf("e3d5"), listOf(Ev(-900, "e3d5"), Ev(300, "e8d7")))
        assertEquals(Classification.BEST, classifyGame(r)[0])
    }

    @Test fun greatNeedsALargeGapAndASecondLine() {
        val ev = { cp2: Int? -> rows(startpos, listOf("e2e4"), listOf(Ev(300, "e2e4", cp2 = cp2), Ev(300, "e7e5"))) }
        assertEquals(Classification.GREAT, classifyGame(ev(0))[0]) // 75% vs 50%
        assertEquals(Classification.BEST, classifyGame(ev(250))[0]) // gap under 10
        assertEquals(Classification.BEST, classifyGame(ev(null))[0]) // unknown is not "only move"
    }

    @Test fun noGreatWhenTheAlternativeStillWins() {
        val mate = rows(startpos, listOf("e2e4"), listOf(Ev(300, "e2e4", cp2 = 500), Ev(300, "e7e5")))
        assertEquals(Classification.BEST, classifyGame(mate)[0]) // +5 alternative is ~86%
        val great = rows(startpos, listOf("e2e4"), listOf(Ev(300, "e2e4", cp2 = 0), Ev(300, "e7e5")))
        assertEquals(Classification.GREAT, classifyGame(great)[0])
    }

    @Test fun recaptureIsNotGreat() {
        val r = rows("3qk3/8/8/3p4/4P3/8/8/4K3 w - - 0 1", listOf("e4d5", "d8d5"),
            listOf(Ev(0, "e4d5", cp2 = -400), Ev(0, "d8d5", cp2 = 400), Ev(0, "e1e2")))
        assertEquals(listOf(Classification.GREAT, Classification.BEST, null), classifyGame(r))
    }

    @Test fun missIsAMistakeRightAfterTheOpponentErred() {
        // ...e5 hands White +300; Nf3 then gives most of it back (+150 cp) but stays above where White stood before.
        val miss = rows(startpos, opening, listOf(Ev(0, "a2a3"), Ev(0, "e7e5"), Ev(300, "d2d4"), Ev(150, "a7a6"), Ev(150, "a7a6")))
        assertEquals(Classification.MISS, classifyGame(miss)[2])
        // Losing outright after the opponent's error is still a blunder.
        val lost = rows(startpos, opening, listOf(Ev(0, "a2a3"), Ev(0, "e7e5"), Ev(300, "d2d4"), Ev(-300, "a7a6"), Ev(-300, "a7a6")))
        assertEquals(Classification.BLUNDER, classifyGame(lost)[2])
        // Without an opponent error first it is a plain mistake.
        val plain = rows(startpos, opening, listOf(Ev(0, "a2a3"), Ev(0, "e7e5"), Ev(0, "d2d4"), Ev(-150, "a7a6"), Ev(-150, "a7a6")))
        assertEquals(Classification.MISTAKE, classifyGame(plain)[2])
    }

    @Test fun mateGivenIsBest() {
        val r = rows("6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1", listOf("a1a8"), listOf(Ev(0, "a1a7"), Ev(0, "x")))
            .let { it.dropLast(1) + it.last().copy(cp = null, mate = 0) }
        assertEquals(Classification.BEST, classifyGame(r)[0])
        assertNull(classifyGame(r)[1])
    }

    @Test fun oldAndUnknownStoredNamesParse() {
        for (n in listOf("BEST", "GOOD", "INACCURACY", "MISTAKE", "BLUNDER")) assertEquals(n, parseClassification(n)?.name)
        assertNull(parseClassification("SPECTACULAR"))
        assertNull(parseClassification(null))
    }
}
