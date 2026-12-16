package com.abhinavxt.chessview.data.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpeningChecksTest {
    private val check = CHECKS.getValue(LessonId.DEVELOP_CASTLE)

    @Test fun rightForBothColours() {
        for (white in listOf(true, false)) {
            val v = check.check(inputOf(DEVELOPED, white = white)!!)
            assertTrue(v.toString(), v.applicable && v.success)
            assertEquals("✓ Castled on move ${if (white) 4 else 6} with your minor pieces developed.", v.message)
            assertTrue(v.evidence.single().good)
        }
    }

    @Test fun wrongWhenKingStaysHome() {
        val w = check.check(inputOf(SHUFFLED, white = true)!!)
        assertTrue(w.applicable && !w.success)
        assertEquals("✗ After move 10 your king was still on e1, with Nb1, Bc1 and Bf1 at home.", w.message)
        assertEquals(listOf(Evidence(18, false, "King still on e1")), w.evidence)
        val b = check.check(inputOf(SHUFFLED, white = false)!!)
        assertEquals("✗ After move 10 your king was still on e8, with Bc8, Bf8 and Ng8 at home.", b.message)
        assertEquals(19, b.evidence.single().ply)
    }

    @Test fun wrongWhenCastledButPiecesAtHome() {
        // White castles at once with the bishops and queen's knight at home.
        val sans = "Nf3 Nf6 g3 g6 Bg2 Bg7 O-O O-O d3 d6 c3 c6 a3 a6 h3 h6 a4 a5 Re1 Re8".split(' ')
        val v = check.check(inputOf(sans)!!)
        assertTrue(v.applicable && !v.success)
        assertEquals("✗ You castled on move 4, but after move 10 Nb1 and Bc1 were still at home.", v.message)
    }

    @Test fun notApplicableShortGame() {
        val v = check.check(inputOf(DEVELOPED.take(17))!!)
        assertFalse(v.applicable)
    }

    @Test fun notApplicableWhenKingForcedOutOfCheck() {
        val v = check.check(inputOf(FRIED_LIVER, white = false)!!)
        assertFalse(v.applicable)
        assertTrue(v.message, v.message.contains("out of check"))
        assertTrue(check.check(inputOf(FRIED_LIVER, white = true)!!).applicable)
    }

    @Test fun notApplicableQueenless() {
        val sans = "e4 e5 Qh5 Nc6 Qxe5+ Nxe5 d4 Nc6 Nf3 Nf6 Bd3 d5 exd5 Nxd5 O-O Bg4 Re1+ Be7 c4 Nf6 Nc3 O-O Bf4 Re8 Rad1 Bxf3".split(' ')
        val v = check.check(inputOf(sans)!!)
        assertFalse(v.toString(), v.applicable)
        assertTrue(v.message.contains("queen"))
    }

    @Test fun notApplicableFromAnOddStartAndMissingSan() {
        val fen = "rnbqkbnr/pppppppp/8/8/8/8/PPPP1PPP/RNBQKBNR w KQkq - 0 1" // no e-pawn for White
        val sans = "Nf3 Nf6 Nc3 Nc6 a3 a6 h3 h6 a4 a5 h4 h5 b3 b6 d3 d6 g3 g6 Rb1 Rb8".split(' ')
        assertFalse(check.check(inputOf(sans, initialFen = fen)!!).applicable)
        // Stored SAN is optional: the checker derives it from the move.
        val input = inputOf(DEVELOPED)!!
        val bare = LessonInput(input.game, input.rows.map { it.copy(san = null) }, true, input.outcome, input.endReason,
            input.summary, input.cls, input.clocks, input.spent, input.baseSecs)
        assertTrue(check.check(bare).success)
    }

    @Test fun incompleteAnalysisGivesNoInput() {
        val rows = rowsOf(DEVELOPED).map { it.copy(classification = null) }
        assertEquals(null, LessonInput.from(inputOf(DEVELOPED)!!.game, rows, true,
            com.abhinavxt.chessview.data.insights.Outcome.Win, com.abhinavxt.chessview.data.insights.EndReason.Resignation))
        assertEquals(10, inputOf(DEVELOPED)!!.myPlies.size)
    }

    @Test fun castledAndDevelopedStillCountsWithAQueenOff() {
        val sans = "e4 e5 Qh5 Nc6 Qxe5+ Nxe5 Nc3 Nf6 Nf3 d6 Bb5+ c6 Be2 Be7 O-O O-O d3 Bg4 Bg5 h6".split(' ')
        for (white in listOf(true, false)) {
            val v = check.check(inputOf(sans, white = white)!!)
            assertTrue(v.toString(), v.applicable && v.success)
        }
    }

    @Test fun aKingMoveOutOfCheckAfterCastlingDoesNotExcuse() {
        val sans = "e4 e5 Nc3 Nc6 Bc4 Bc5 Nge2 Nf6 O-O Ng4 h3 Nxf2 Rxf2 Bxf2+ Kh1 O-O d3 d6 Bg5 Qd7".split(' ')
        val v = check.check(inputOf(sans, white = true)!!)
        assertTrue(v.toString(), v.applicable && v.success)
        assertEquals("✓ Castled on move 5 with your minor pieces developed.", v.message)
    }
}
