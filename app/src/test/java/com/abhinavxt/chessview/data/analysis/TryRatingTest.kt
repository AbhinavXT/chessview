package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.chess.START_FEN
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TryRatingTest {
    private fun s(cp: Int) = cp to null as Int?

    @Test fun bestMoveIsBest() {
        val r = rateTry(START_FEN, s(30), "e2e4", "e2e4", s(30), 20, true)!!
        assertEquals(Classification.BEST, r.cls)
        assertFalse(r.provisional)
    }

    @Test fun whiteDropClassifiedWithThresholds() {
        // +400 -> +0 is a big win% drop for White
        val r = rateTry(START_FEN, s(400), "e2e4", "a2a3", s(0), 20, true)!!
        assertEquals(Classification.BLUNDER, r.cls)
        assertTrue(r.drop >= Thresholds.BLUNDER)
        val small = rateTry(START_FEN, s(30), "e2e4", "d2d4", s(25), 20, true)!!
        assertEquals(Classification.EXCELLENT, small.cls)
    }

    @Test fun blackMoverUsesBlackPov() {
        val fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"
        // Black moves; White score rising from 0 to +400 hurts Black
        assertEquals(Classification.BLUNDER, rateTry(fen, s(0), "e7e5", "a7a6", s(400), 20, true)!!.cls)
        // a good Black move (White POV 0 -> -50) is not a drop; the same swing for White's best-less move would be
        assertEquals(Classification.EXCELLENT, rateTry(fen, s(0), "e7e5", "a7a6", s(-50), 20, true)!!.cls)
        assertEquals(Classification.EXCELLENT, rateTry(START_FEN, s(0), "e2e4", "a2a3", s(50), 20, true)!!.cls)
        assertTrue(rateTry(START_FEN, s(0), "e2e4", "a2a3", s(-50), 20, true)!!.drop > 0)
        assertTrue(rateTry(fen, s(0), "e7e5", "a7a6", s(50), 20, true)!!.drop > 0)
        assertTrue(rateTry(fen, s(0), "e7e5", "a7a6", s(-50), 20, true)!!.drop < 0)
    }

    @Test fun mateScores() {
        // Walking into mate: White had +100, after the move Black mates in 2 (White POV -2)
        val r = rateTry(START_FEN, s(100), "e2e4", "f2f3", null to -2, 20, true)!!
        assertEquals(Classification.BLUNDER, r.cls)
        // Delivering mate is BEST even when the engine preferred another move
        val fen = "r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4"
        val m = rateTry(fen, null to 1, "h5f7", "h5f7", null to 0, 20, true)!!
        assertEquals(Classification.BEST, m.cls)
        assertEquals(Classification.BEST, rateTry(fen, null to 3, "c4f7", "h5f7", null to 0, 20, true)!!.cls)
    }

    @Test fun provisionalAndMissing() {
        assertTrue(rateTry(START_FEN, s(0), null, "e2e4", s(0), 9, true)!!.provisional)
        assertTrue(rateTry(START_FEN, s(0), null, "e2e4", s(0), 20, false)!!.provisional)
        assertNull(rateTry(START_FEN, null, null, "e2e4", s(0), 20, true))
        assertNull(rateTry(START_FEN, s(0), null, "e2e5", s(0), 20, true))
    }

    private fun row(cp2: Int? = 20) = PlyAnalysisEntity(
        1L, 0, START_FEN, "a2a3", "a3", 30, null, "e2e4", "e2e4", 20, "BLUNDER",
        cp2 = cp2, mate2 = null, secondMove = "d2d4",
    )

    @Test fun promotionTryIsRated() {
        val fen = "7k/4P3/8/8/8/8/8/4K3 w - - 0 1"
        assertEquals(Classification.BEST, rateTry(fen, s(900), "e7e8q", "e7e8q", s(900), 20, true)!!.cls)
        assertEquals(Classification.BLUNDER, rateTry(fen, s(900), "e7e8q", "e7e8n", s(-200), 20, true)!!.cls)
        assertNull(rateTry(fen, s(900), "e7e8q", "e7e8", s(900), 20, true))
    }

    @Test fun blackRetryAndMate2() {
        val fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"
        val b = PlyAnalysisEntity(1L, 1, fen, "a7a6", "a6", -30, null, "e7e5", "e7e5", 20, "MISTAKE",
            cp2 = -10, mate2 = null, secondMove = "c7c5")
        assertEquals(RetryVerdict.GOOD_TOO, judgeRetry(b, "c7c5", null)) // Black loses 2 win% only
        assertNull(judgeRetry(b.copy(cp2 = 300), "c7c5", null)) // worse for Black by a lot: waits
        // second line is a mate against the mover: not accepted
        assertNull(judgeRetry(b.copy(cp2 = null, mate2 = 3), "c7c5", null))
        // second line is a mate for the mover while best is also winning: accepted
        assertEquals(RetryVerdict.GOOD_TOO, judgeRetry(b.copy(cp = null, mate = -2, cp2 = null, mate2 = -4), "c7c5", null))
    }

    private fun tr(drop: Double, prov: Boolean = false) = TryRating(Classification.GOOD, drop, prov)

    @Test fun retryTable() {
        assertEquals(RetryVerdict.BEST, judgeRetry(row(), "e2e4", null))
        assertEquals(RetryVerdict.PLAYED, judgeRetry(row(), "a2a3", null))
        assertEquals(RetryVerdict.GOOD_TOO, judgeRetry(row(), "d2d4", null)) // second line within ACCEPT
        assertNull(judgeRetry(row(cp2 = -300), "d2d4", null)) // second line too weak: waits for rating
        assertEquals(RetryVerdict.WRONG, judgeRetry(row(cp2 = -300), "d2d4", tr(20.0)))
        assertNull(judgeRetry(row(), "b2b3", null))
        assertNull(judgeRetry(row(), "b2b3", tr(0.0, prov = true)))
        assertEquals(RetryVerdict.GOOD_TOO, judgeRetry(row(), "b2b3", tr(PuzzleRules.ACCEPT)))
        assertEquals(RetryVerdict.WRONG, judgeRetry(row(), "b2b3", tr(PuzzleRules.ACCEPT + 0.1)))
    }
}
