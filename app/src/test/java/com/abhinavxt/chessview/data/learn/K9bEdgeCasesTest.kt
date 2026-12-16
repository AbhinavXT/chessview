package com.abhinavxt.chessview.data.learn

import com.abhinavxt.chessview.data.insights.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun String.sans() = split(' ')

class K9bEdgeCasesTestTrades {
    private val check = CHECKS.getValue(LessonId.TRADES)
    // Black to move, white leads by exactly 2 (13 v 11).
    private val minus2 = "4r1k1/5ppp/8/4n3/8/5N2/PPP3PP/5RK1 b - - 0 1"
    private val minus1 = "4r1k1/p4ppp/8/4n3/8/5N2/PPP3PP/5RK1 b - - 0 1"
    private val badCp = { r: Int -> if (r == 0) 0 else 300 }

    @Test fun deficitOfExactlyTwoIsBad() {
        val v = check.check(inputOf("Nxf3+ Rxf3 Kf8 Rf2 Ke7 Kf1".sans(), white = false, initialFen = minus2, cp = badCp)!!)
        assertTrue(v.toString(), v.applicable && !v.success)
        assertTrue(v.message, v.message.contains("2 points behind"))
    }

    @Test fun deficitOfOneIsNotApplicable() {
        assertFalse(check.check(inputOf("Nxf3+ Rxf3 Kf8 Rf2 Ke7 Kf1".sans(), white = false, initialFen = minus1, cp = badCp)!!).applicable)
    }

    @Test fun whiteBehindTradingIsBadToo() {
        val fen = "5rk1/ppp3pp/5n2/8/4N3/8/5PPP/4R1K1 w - - 0 1"
        val v = check.check(inputOf("Nxf6+ Rxf6 Re2 Kf7 Kf1 Kg6".sans(), initialFen = fen, cp = { if (it == 0) 0 else -300 })!!)
        assertTrue(v.toString(), v.applicable && !v.success)
        assertEquals(0, v.evidence.first().ply)
    }

    @Test fun blackTradingWhenAheadIsGood() {
        val fen = "5rk1/ppp3pp/5n2/8/4N3/8/5PPP/4R1K1 b - - 0 1"
        val v = check.check(inputOf("Nxe4 Rxe4 Kf7 Kf1 Kg6 Ke2".sans(), white = false, initialFen = fen)!!)
        assertTrue(v.toString(), v.applicable && v.success)
        assertTrue(v.message, v.message.startsWith("✓ Rule of thumb: you traded pieces when ahead"))
    }

    @Test fun whiteTradingWhenAheadByExactlyTwoIsGood() {
        val v = check.check(inputOf("Nxe5 Rxe5 Rf2 Kf8 Kf1 Ke7".sans(), initialFen = minus2.replace(" b ", " w "))!!)
        assertTrue(v.toString(), v.applicable && v.success && v.evidence.all { it.good } && v.evidence.isNotEmpty())
    }

    @Test fun captureWithoutRecaptureIsNotATrade() {
        val fen = "4r1k1/5ppp/8/4n3/8/5N2/PPP1BPPP/3R2K1 b - - 0 1"
        val v = check.check(inputOf("Nxf3+ Kf1 Kf8 Rd2 Ke7 Rd1".sans(), white = false, initialFen = fen, cp = badCp)!!)
        assertTrue(v.toString(), v.applicable && v.success)
        assertTrue(v.message, v.message.contains("did not trade"))
    }

    @Test fun unequalValuesAreNotATrade() {
        // My knight takes a rook (5), bishop retakes my knight (3): not within one.
        val fen = "4r1k1/5ppp/8/4n3/8/5R2/PPP1BPPP/6K1 b - - 0 1"
        val v = check.check(inputOf("Nxf3+ Bxf3 Kf8 Kf1 Ke7 Ke2".sans(), white = false, initialFen = fen, cp = badCp)!!)
        assertTrue(v.toString(), v.applicable && v.success)
    }

    @Test fun tradesDuringTheOpeningAreIgnored() {
        // White is a queen down but it is move 4 with more than ten pieces: still the opening.
        val fen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNB1KBNR w KQkq - 0 1"
        val v = check.check(inputOf("e4 e5 Nf3 Nc6 Bb5 Nf6 Bxc6 dxc6".sans(), initialFen = fen)!!)
        assertFalse(v.toString(), v.applicable)
    }

    @Test fun promotionCaptureDoesNotCrash() {
        val v = check.check(inputOf("bxa8=N Rxa8 Kf2 Rb8".sans(), initialFen = "nr5k/1P6/8/8/8/8/8/6K1 w - - 0 1", cp = { if (it == 0) 0 else -300 })!!)
        assertTrue(v.toString(), v.applicable)
    }
}

class K9bEdgeCasesTestRookFiles {
    private val check = CHECKS.getValue(LessonId.ROOK_FILES)
    private val fen = "r4rk1/ppq2ppp/2p2n2/8/8/2P2N2/PPQ2PPP/R4RK1 w - - 0 1"
    private val shuffle = "Qb3 Qb6 Qc2 Qc7".sans()

    @Test fun blackRookTakingAnOpenFile() {
        val v = check.check(inputOf("Rfd1 Rfd8".sans() + (shuffle + shuffle + shuffle + shuffle).take(14), white = false, initialFen = fen)!!)
        assertTrue(v.toString(), v.applicable && v.success)
        assertEquals("✓ Rule of thumb: you put a rook on an open file (after 1... Rfd8).", v.message)
        assertEquals(1, v.evidence.single().ply)
    }

    @Test fun halfOpenFileCountsWhenOnlyTheOpponentHasAPawnThere() {
        val half = "5rk1/p1q2ppp/2p2n2/8/8/2P2N2/1PQ2PPP/R4RK1 w - - 0 1"
        val v = check.check(inputOf((shuffle + shuffle + shuffle + shuffle), initialFen = half)!!)
        assertTrue(v.toString(), v.applicable && v.success)
    }

    @Test fun fourteenPliesIsTooShort() {
        assertFalse(check.check(inputOf((shuffle + shuffle + shuffle + shuffle).take(14), initialFen = fen)!!).applicable)
    }

    @Test fun fifteenPliesIsStillTooShortForSixteenPlies() {
        // Spec: "middlegame >= 16 plies". 15 plies played are 16 positions; the code counts positions.
        assertFalse(check.check(inputOf((shuffle + shuffle + shuffle + shuffle).take(15), initialFen = fen)!!).applicable)
    }

    @Test fun aFileThatOpensMidGameIsUsed() {
        val start = "r2q1rk1/ppp2ppp/5n2/3p4/4P3/5N2/PPPP1PPP/R2Q1RK1 w - - 0 1"
        val rooks = "Rb1 Rb8 Ra1 Ra8".sans()
        val v = check.check(inputOf("exd5 Nxd5 Re1 Re8".sans() + rooks + rooks + rooks, initialFen = start)!!)
        assertTrue(v.toString(), v.applicable && v.success)
        assertEquals(2, v.evidence.single().ply)
    }
}

class K9bEdgeCasesTestKingActive {
    private val check = CHECKS.getValue(LessonId.KING_ACTIVE)
    private val whiteFen = "7r/6k1/8/8/8/8/1K6/R7 w - - 0 1"
    private val rookDance = "Rh7 Ra2 Rh8 Ra1 Rh7 Ra2 Rh8 Ra1 Rh7 Ra2".sans()

    private fun asWhite(first: String, fen: String = whiteFen) =
        check.check(inputOf(listOf(first) + "Rh7 Ra2 Rh8 Ra1 Rh7 Ra2 Rh8 Ra1 Rh7 Ra2".sans(), initialFen = fen)!!)

    private fun asBlack(first: String, fen: String) =
        check.check(inputOf("Ra2 $first Ra1 Rh7 Ra2 Rh8 Ra1 Rh7 Ra2 Rh8 Ra1 Rh7".sans(), white = false, initialFen = fen)!!)

    @Test fun whiteKingOnThirdRankOutsideCentreIsInactive() {
        val v = asWhite("Kb3")
        assertTrue(v.toString(), v.applicable && !v.success)
        assertEquals("✗ Rule of thumb: in the endgame your king stayed on b3 for 6 moves.", v.message)
    }

    @Test fun whiteKingOnC3IsActive() {
        val v = asWhite("Kc3")
        assertTrue(v.toString(), v.success)
        assertEquals("✓ Rule of thumb: your king was active by move 1 (c3).", v.message)
    }

    @Test fun whiteKingOnFourthRankEdgeIsActive() {
        assertTrue(asWhite("Ka4", "7r/6k1/8/8/8/K7/8/R7 w - - 0 1").success)
    }

    @Test fun blackKingOnSixthRankIsInactiveButFifthIsActive() {
        val g6 = "7r/8/6k1/8/8/8/1K6/R7 w - - 0 1"
        val inactive = asBlack("Kh6", g6)
        assertTrue(inactive.toString(), inactive.applicable && !inactive.success)
        assertEquals("✗ Rule of thumb: in the endgame your king stayed on h6 for 6 moves.", inactive.message)
        val active = asBlack("Kg5", g6)
        assertTrue(active.toString(), active.success)
        assertEquals("✓ Rule of thumb: your king was active by move 1 (g5).", active.message)
    }

    @Test fun blackKingOnF6IsActive() {
        assertTrue(asBlack("Kf6", "7r/6k1/8/8/8/8/1K6/R7 w - - 0 1").success)
    }

    // Both queens and rooks on at the start (4 pieces: ENDGAME phase), queens trade on the first move.
    private val queens = "3qr1k1/5ppp/8/8/8/8/5PPP/3QR1K1 w - - 0 1"
    private val walk = "Qxd8 Rxd8 Kf1 Ra8 Kg1 Rd8 Kf1 Ra8 Kg1 Rd8 Kf1 Ra8 Kg1".sans()

    @Test fun sixQueenlessMovesApply() {
        val v = check.check(inputOf(walk, initialFen = queens)!!)
        assertTrue(v.toString(), v.applicable && !v.success)
        assertEquals("✗ Rule of thumb: in the endgame your king stayed on g1 for 6 moves.", v.message)
    }

    @Test fun fiveQueenlessMovesDoNot() {
        assertFalse(check.check(inputOf(walk.dropLast(1), initialFen = queens)!!).applicable)
    }

    @Test fun queensOnForTheWholeEndgameIsNotApplicable() {
        val fen = "3q2k1/5ppp/8/8/8/8/5PPP/3Q2K1 w - - 0 1"
        val sans = "Qd2 Qd7 Qd1 Qd8 Qd2 Qd7 Qd1 Qd8 Qd2 Qd7 Qd1 Qd8 Qd2".sans()
        assertFalse(check.check(inputOf(sans, initialFen = fen)!!).applicable)
    }
}

class K9bEdgeCasesTestTechnique {
    private val check = CHECKS.getValue(LessonId.TECHNIQUE)
    private val kqk = "4k3/8/8/8/8/8/8/Q3K3 w - - 0 1"

    @Test fun defenderOfAQueenEndingWinsAnyResultAtLeastALoss() {
        // Black defends K+Q v K: par is a loss, so loss, draw and win all pass.
        for (o in Outcome.entries) {
            val v = check.check(inputOf("Qa4+ Ke7 Qb4+ Ke6".sans(), white = false, outcome = o, initialFen = kqk, cp = { 1000 })!!)
            assertTrue(o.toString() + v, v.applicable && v.success)
            assertTrue(v.message, v.message.startsWith("✓ K+Q v K from move 1: par was a loss"))
        }
    }

    @Test fun drawishParFailsOnALoss() {
        // I (White) defend K+R v K+R+P; the engine says about level, then I lose.
        val fen = "r3k3/p7/8/8/8/8/8/1R4K1 w - - 0 1"
        val v = check.check(inputOf("Rb2 Kd7 Rb1 Kc7".sans(), outcome = Outcome.Loss, initialFen = fen, cp = { -50 })!!)
        assertTrue(v.toString(), v.applicable && !v.success)
        assertEquals("✗ K+R+P v K+R from move 1: par was a draw; the game was lost.", v.message)
    }

    @Test fun winningParFailsOnADraw() {
        val v = check.check(inputOf("Qa4+ Ke7 Qb4+ Ke6".sans(), white = true, outcome = Outcome.Draw, initialFen = kqk, cp = { 1000 })!!)
        assertTrue(v.toString(), v.applicable && !v.success)
        assertTrue(v.message, v.message.contains("par was a win; the game was drawn"))
    }

    @Test fun entryAfterACaptureUsesThatRow() {
        // K+P v K+R is not a signature; Kxg2 reaches K+P v K at row 1.
        val fen = "4k3/8/8/8/8/8/4P1r1/5K2 w - - 0 1"
        val v = check.check(inputOf("Kxg2 Kd7 e4 Ke6".sans(), initialFen = fen, cp = { if (it == 0) 0 else 1000 })!!)
        assertTrue(v.toString(), v.applicable && v.success)
        assertEquals("✓ K+P v K from move 1: par was a win; the game was won.", v.message)
        assertEquals(1, v.evidence.single().ply)
    }

    @Test fun oneMoveGameStillWorks() {
        val v = check.check(inputOf(listOf("Qa4+"), initialFen = kqk, cp = { 1000 })!!)
        assertTrue(v.toString(), v.applicable && v.success)
    }

    @Test fun nonSignatureEndingsAreNotApplicable() {
        for (fen in listOf("4k3/p7/8/8/8/8/8/R3K3 w - - 0 1", "4k3/8/8/8/8/8/8/Q3K2q w - - 0 1", "4k3/8/8/8/8/8/PP6/4K3 w - - 0 1", "4k3/8/8/8/8/8/8/R2RK3 w - - 0 1")) {
            val v = check.check(inputOf("Kd2 Kd7".sans(), initialFen = fen)!!)
            assertFalse(fen + v, v.applicable)
        }
    }
}
