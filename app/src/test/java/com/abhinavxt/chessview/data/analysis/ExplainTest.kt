package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.data.analysis.Classification.BEST
import com.abhinavxt.chessview.data.analysis.Classification.BLUNDER
import com.abhinavxt.chessview.data.analysis.Classification.GOOD
import com.abhinavxt.chessview.data.analysis.Classification.INACCURACY
import com.abhinavxt.chessview.data.analysis.Classification.MISTAKE
import com.abhinavxt.chessview.data.analysis.ExplanationKind.*
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExplainTest {
    private class Case(val before: PlyAnalysisEntity, val after: PlyAnalysisEntity)

    /** Rows for one move; the after-FEN is produced by playing [move], which also proves the FEN and move are legal. */
    private fun case(
        fen: String, move: String,
        best: String? = null, pv: String = best ?: "", mate: Int? = null, cp: Int? = 0,
        afterBest: String? = null, afterPv: String = afterBest ?: "", afterMate: Int? = null, afterCp: Int? = 0,
    ): Case {
        val afterFen = Position.fromFen(fen).play(move).fen
        fun row(f: String, m: String?, b: String?, p: String, mt: Int?, c: Int?) =
            PlyAnalysisEntity(1, 0, f, m, null, if (mt == null) c else null, mt, b, p, 16, null)
        return Case(row(fen, move, best, pv, mate, cp), row(afterFen, null, afterBest, afterPv, afterMate, afterCp))
    }

    private fun Case.explain(c: Classification) = explain(before, after, c)

    // ---- 1 MISSED_MATE
    private val mateW = "6k1/5ppp/8/8/8/8/8/R3K3 w - - 0 1" // Ra8#
    private val mateB = "r3k3/8/8/8/8/8/5PPP/6K1 b - - 0 1" // ...Ra1#

    @Test fun missedMate() {
        val w = case(mateW, "e1d2", best = "a1a8", mate = 1, afterCp = 900).explain(MISTAKE)!!
        assertEquals(MISSED_MATE, w.kind); assertEquals("Missed mate in 1: Ra8#", w.text); assertEquals("a1a8", w.arrow)
        val b = case(mateB, "e8d7", best = "a8a1", mate = -1, afterCp = -900).explain(BLUNDER)!!
        assertEquals("Missed mate in 1: …Ra1#", b.text)
    }

    @Test fun missedMateNegatives() {
        assertNull(case(mateW, "e1d2", best = "a1a8", mate = 1, afterCp = 900).explain(BEST)) // best move: suppressed
        // Mate was still available after the move: not missed (inaccuracy is not bad, so nothing else fires).
        assertNull(case(mateW, "e1d2", best = "a1a8", mate = 1, afterMate = 2).explain(INACCURACY))
        // An inaccuracy is too mild for a "missed" claim even with a mate on the board.
        assertNull(case(mateW, "e1d2", best = "a1a8", mate = 1, afterCp = 900).explain(INACCURACY))
        // Mate favoured the opponent, not the mover.
        assertNull(case(mateW, "e1d2", best = "a1a8", mate = -1, afterCp = 900).explain(MISTAKE))
        // Mate score 0 in the before row means the mover is mated.
        assertNull(case(mateW, "e1d2", best = "a1a8", mate = 0, afterCp = 900).explain(MISTAKE))
    }

    // ---- 2 ALLOWS_MATE
    private val allowW = "4r1k1/5ppp/8/8/8/4B3/5PPP/6K1 w - - 0 1" // Bd4?? Re1#
    private val allowB = "6k1/5ppp/4b3/8/8/8/5PPP/4R1K1 b - - 0 1" // ...Bd5?? Re8#

    @Test fun allowsMate() {
        val w = case(allowW, "e3d4", afterBest = "e8e1", afterMate = -1).explain(BLUNDER)!!
        assertEquals(ALLOWS_MATE, w.kind); assertEquals("Allows mate in 1: …Re1#", w.text); assertEquals("e8e1", w.arrow)
        val b = case(allowB, "e6d5", afterBest = "e1e8", afterMate = 1).explain(BLUNDER)!!
        assertEquals("Allows mate in 1: Re8#", b.text)
    }

    @Test fun allowsMateNegatives() {
        // Already getting mated before the move.
        assertEquals(ALLOWS, case(allowW, "e3d4", mate = -1, afterBest = "e8e1", afterMate = -1).explain(BLUNDER)!!.kind)
        // Mate favours the mover (a mate score for White after White's move).
        assertNull(case(allowW, "e3d4", afterBest = "e8e1", afterMate = 1).explain(BEST))
        // No mate at all.
        assertNull(case(allowW, "e3d4", afterBest = "e8e1", afterCp = 0).explain(BEST))
        // A best move in a lost position (after shows mate against the mover) is not blamed.
        assertNull(case(allowW, "e3d4", afterBest = "e8e1", afterMate = -1).explain(BEST))
        // after.mate == 0 means the opponent is mated: not "allows mate"; falls to the generic rule.
        assertEquals(ALLOWS, case(allowW, "e3d4", afterBest = "e8e1", afterMate = 0).explain(MISTAKE)!!.kind)
    }

    // ---- 3 HANGS_PIECE
    private val moveToHang = "4k3/1b6/8/8/8/8/8/4K1N1 w - - 0 1"

    @Test fun hangsPiece() {
        val moved = case(moveToHang, "g1f3", afterBest = "b7f3").explain(BLUNDER)!!
        assertEquals(HANGS_PIECE, moved.kind)
        assertEquals("Moves the knight to f3, where it can be taken (…Bxf3)", moved.text); assertEquals("b7f3", moved.arrow)
        val left = case("4k3/1b6/8/8/8/5N2/8/4K3 w - - 0 1", "e1d1", afterBest = "b7f3").explain(MISTAKE)!!
        assertEquals("Leaves the knight on f3 unprotected (…Bxf3+)", left.text)
        val cheaper = case("4k3/8/8/8/4p3/5N2/6P1/4K3 w - - 0 1", "e1d1", afterBest = "e4f3").explain(MISTAKE)!!
        assertEquals("Leaves the knight on f3 attacked by a cheaper piece (…exf3)", cheaper.text)
        val black = case("4k1n1/8/8/8/8/8/1B6/4K3 b - - 0 1", "g8f6", afterBest = "b2f6").explain(BLUNDER)!!
        assertEquals("Moves the knight to f6, where it can be taken (Bxf6)", black.text)
    }

    @Test fun hangsPieceNegatives() {
        // Defended by a pawn against an equal-value attacker.
        val defended = case("4k3/1b6/8/8/8/5N2/6P1/4K3 w - - 0 1", "e1d1", afterBest = "b7f3").explain(BLUNDER)
        assertEquals(ALLOWS, defended!!.kind)
        // Not a bad move.
        assertNull(case(moveToHang, "g1f3", afterBest = "b7f3").explain(INACCURACY))
        assertNull(case(moveToHang, "g1f3", afterBest = "b7f3").explain(GOOD))
        // A hanging pawn is not worth a "piece" explanation.
        val pawn = case("4k3/1b6/8/8/8/5P2/8/4K3 w - - 0 1", "e1d1", afterBest = "b7f3").explain(BLUNDER)
        assertEquals(ALLOWS, pawn!!.kind)
    }

    // ---- 4 BAD_CAPTURE
    private val rookTakes = "4r1k1/8/8/4p3/8/6B1/8/4R1K1 w - - 0 1"

    @Test fun badCapture() {
        val w = case(rookTakes, "e1e5", afterBest = "e8e5", afterPv = "e8e5 g1f1").explain(BLUNDER)!!
        assertEquals(BAD_CAPTURE, w.kind); assertEquals("Rxe5 loses material: …Rxe5", w.text); assertEquals("e8e5", w.arrow)
        val b = case("4r1k1/8/6b1/8/4P3/8/8/4R1K1 b - - 0 1", "e8e4", afterBest = "e1e4", afterPv = "e1e4 g8f8").explain(BLUNDER)!!
        assertEquals("…Rxe4 loses material: Rxe4", b.text)
    }

    @Test fun badCaptureNegatives() {
        // The recapture is recaptured: an even trade for the pawn.
        val traded = case(rookTakes, "e1e5", afterBest = "e8e5", afterPv = "e8e5 g3e5").explain(BLUNDER)
        assertEquals(ALLOWS, traded!!.kind)
        // The reply ends the line: the recapture is unknown, so nothing is claimed about material.
        assertEquals(ALLOWS, case(rookTakes, "e1e5", afterBest = "e8e5").explain(BLUNDER)!!.kind)
        // Not a capture.
        assertEquals(ALLOWS, case(rookTakes, "e1e2", afterBest = "e8e7").explain(BLUNDER)!!.kind)
        // Not a bad move.
        assertNull(case(rookTakes, "e1e5", afterBest = "e8e5").explain(GOOD))
    }

    // ---- 5 ALLOWS_FORK
    private val allowsForkW = "4k3/8/8/8/8/4n3/7P/R3K3 w - - 0 1"

    @Test fun allowsFork() {
        val w = case(allowsForkW, "h2h3", afterBest = "e3c2").explain(BLUNDER)!!
        assertEquals(ALLOWS_FORK, w.kind); assertEquals("Allows a fork: …Nc2+ hits the king and the rook on a1", w.text); assertEquals("e3c2", w.arrow)
        val b = case("r3k3/7p/4N3/8/8/8/8/4K3 b - - 0 1", "h7h6", afterBest = "e6c7").explain(MISTAKE)!!
        assertEquals("Allows a fork: Nc7+ hits the king and the rook on a8", b.text)
    }

    @Test fun allowsForkNegatives() {
        // Only the king is hit: falls through to the generic "Allows".
        val single = case("4k3/8/8/8/8/4n3/7P/4K3 w - - 0 1", "h2h3", afterBest = "e3c2").explain(BLUNDER)!!
        assertEquals(ALLOWS, single.kind)
        assertNull(case(allowsForkW, "h2h3", afterBest = "e3c2").explain(INACCURACY))
    }

    // ---- 6 MISSED_FORK
    private val forkW = "r3k3/8/4N3/8/8/8/8/4K3 w - - 0 1"

    @Test fun missedFork() {
        val w = case(forkW, "e1d1", best = "e6c7").explain(MISTAKE)!!
        assertEquals(MISSED_FORK, w.kind); assertEquals("Missed a fork: Nc7+ hits the king and the rook on a8", w.text); assertEquals("e6c7", w.arrow)
        val b = case("4k3/8/8/8/8/4n3/8/R3K3 b - - 0 1", "e8d8", best = "e3c2").explain(BLUNDER)!!
        assertEquals("Missed a fork: …Nc2+ hits the king and the rook on a1", b.text)
    }

    @Test fun missedForkNegatives() {
        assertNull(case(forkW, "e1d1", best = "e6c7").explain(BEST))
        assertNull(case(forkW, "e1d1", best = "e6c7").explain(INACCURACY)) // mild: no "missed" claim
        // Fork of two defended pawns is no fork.
        assertNull(case("6k1/1p1p4/p3p3/3N4/8/8/8/6K1 w - - 0 1", "g1f1", best = "d5c7").explain(MISTAKE))
    }

    // ---- 7 MISSED_MATERIAL
    private val queenHangs = "4k3/8/8/3q4/8/8/8/3RK3 w - - 0 1"

    @Test fun missedMaterial() {
        val w = case(queenHangs, "e1e2", best = "d1d5", pv = "d1d5 e8e7", afterBest = "d5e4").explain(BLUNDER)!!
        assertEquals(MISSED_MATERIAL, w.kind); assertEquals("Missed winning material: Rxd5", w.text); assertEquals("d1d5", w.arrow)
        val b = case("3rk3/8/8/8/3Q4/8/8/4K3 b - - 0 1", "e8e7", best = "d8d4", pv = "d8d4 e1e2", afterBest = "d4e4").explain(MISTAKE)!!
        assertEquals("Missed winning material: …Rxd4", b.text)
    }

    @Test fun missedMaterialNegatives() {
        // Only a pawn was on offer.
        val pawn = case("4k3/8/8/3p4/8/8/8/3RK3 w - - 0 1", "e1e2", best = "d1d5", pv = "d1d5 e8e7", afterBest = "e8e7").explain(BLUNDER)
        assertEquals(ALLOWS, pawn!!.kind)
        // The played move wins the queen as well (pv of the after row continues the capture).
        val same = case(queenHangs, "d1d5", best = "d1d5", pv = "d1d5 e8e7", afterBest = "e8e7").explain(BLUNDER)
        assertEquals(ALLOWS, same!!.kind)
        assertNull(case(queenHangs, "e1e2", best = "d1d5", pv = "d1d5 e8e7", afterBest = "d5e4").explain(INACCURACY))
    }

    // ---- 8 ALLOWS
    @Test fun allowsFallback() {
        val x = case(queenHangs, "e1e2", afterBest = "d5e4", afterPv = "d5e4 e2f2 e4c2").explain(MISTAKE)!!
        assertEquals(ALLOWS, x.kind); assertEquals("Allows …Qe4+ (best reply: …Qe4+ Kf2 Qc2+)", x.text); assertEquals("d5e4", x.arrow)
        assertEquals("Allows …Qe4+", case(queenHangs, "e1e2", afterBest = "d5e4").explain(MISTAKE)!!.text)
        assertNull(case(queenHangs, "e1e2", afterBest = "d5e4").explain(GOOD))
    }

    // ---- robustness
    @Test fun badDataIsNull() {
        assertNull(case(queenHangs, "e1e2", afterBest = "e2e4").explain(MISTAKE)) // illegal reply
        assertNull(case(queenHangs, "e1e2").explain(MISTAKE)) // no best move, no pv
        assertNull(explain(case(queenHangs, "e1e2").before.copy(fen = "garbage"), case(queenHangs, "e1e2").after, BLUNDER))
        assertNull(explain(case(queenHangs, "e1e2").before.copy(move = null), case(queenHangs, "e1e2").after, BLUNDER))
        assertNull(explain(case(queenHangs, "e1e2").before, case(queenHangs, "e1e2").after, null))
    }

    // ---- MISSED_PIN
    private val pinW = "4k3/8/2n5/8/8/8/8/4KB2 w - - 0 1" // Bb5 pins Nc6, then Bxc6

    @Test fun missedPin() {
        val e = case(pinW, "e1d1", best = "f1b5", pv = "f1b5 e8f8 b5c6", afterBest = "c6e5").explain(BLUNDER)!!
        assertEquals(MISSED_PIN, e.kind); assertEquals("Missed a pin: Bb5 pins the knight on c6 to the king", e.text); assertEquals("f1b5", e.arrow)
        assertNull(case(pinW, "e1d1", best = "f1b5", pv = "f1b5 e8f8 b5c6", afterBest = "c6e5").explain(INACCURACY))
        // No pin (d7 also occupied) means no pin explanation.
        val fen = "4k3/3n4/2n5/8/8/8/8/4KB2 w - - 0 1"
        assertNull(case(fen, "e1d1", best = "f1b5", pv = "f1b5 e8f8 b5c6", afterBest = "c6e5").explain(BLUNDER)?.takeIf { it.kind == MISSED_PIN })
        // Line gain below the threshold: no pin text.
        assertNull(case(pinW, "e1d1", best = "f1b5", pv = "f1b5 e8f8", afterBest = "c6e5").explain(BLUNDER)?.takeIf { it.kind == MISSED_PIN })
    }

    @Test fun pinUnrelatedToGainIsMissedMaterial() {
        // Bxe5 wins a free rook and pins Ng7, but the line never takes the knight.
        val e = case("7k/6n1/8/4r3/8/8/1B6/4K3 w - - 0 1", "e1d1", best = "b2e5", pv = "b2e5 h8g8 e1d1", afterBest = "g7e6").explain(BLUNDER)!!
        assertEquals(MISSED_MATERIAL, e.kind)
        // Same position, but the line wins the pinned knight: genuine pin.
        val p = case("7k/6n1/8/4r3/8/8/1B6/4K3 w - - 0 1", "e1d1", best = "b2e5", pv = "b2e5 h8g8 e5g7", afterBest = "g7e6").explain(BLUNDER)!!
        assertEquals(MISSED_PIN, p.kind)
    }

    // ---- pins to the queen
    private val qPinW = "3qk3/8/5n2/8/8/8/8/2B3K1 w - - 0 1" // Bg5 pins Nf6 to Qd8, then Bxf6
    private val qPinB = "2b1k3/8/8/8/8/5N2/8/3QK3 w - - 0 1" // ...Bg4 would pin Nf3 to Qd1

    @Test fun missedQueenPin() {
        val e = case(qPinW, "g1f1", best = "c1g5", pv = "c1g5 e8f8 g5f6", afterBest = "f6e4").explain(BLUNDER)!!
        assertEquals(MISSED_PIN, e.kind); assertEquals("Missed a pin: Bg5 pins the knight on f6 to the queen", e.text); assertEquals("c1g5", e.arrow)
        assertNull(case(qPinW, "g1f1", best = "c1g5", pv = "c1g5 e8f8 g5f6", afterBest = "f6e4").explain(INACCURACY))
        // The line does not capture: no pin text.
        assertNull(case(qPinW, "g1f1", best = "c1g5", pv = "c1g5 e8f8", afterBest = "f6e4").explain(BLUNDER)?.takeIf { it.kind == MISSED_PIN })
        // Swing below the threshold (a pawn pinned to the queen is worth too little).
        val pawn = "3qk3/8/5p2/8/8/8/8/2B3K1 w - - 0 1"
        assertNull(case(pawn, "g1f1", best = "c1g5", pv = "c1g5 e8f8 g5f6", afterBest = "f6f5").explain(BLUNDER)?.takeIf { it.kind == MISSED_PIN })
    }

    @Test fun allowsQueenPin() {
        val e = case(qPinB, "e1f1", best = "c8g4", afterBest = "c8g4", afterPv = "c8g4 f1e1 g4f3").explain(BLUNDER)!!
        assertEquals(ALLOWS_PIN, e.kind); assertEquals("This allows …Bg4, pinning the knight on f3 to the queen", e.text); assertEquals("c8g4", e.arrow)
        // The line does not capture the pinned piece or the queen.
        val quiet = case(qPinB, "e1f1", best = "c8g4", afterBest = "c8g4", afterPv = "c8g4 f1e1").explain(BLUNDER)
        assertEquals(ALLOWS, quiet!!.kind)
        // Not for a mere inaccuracy.
        assertNull(case(qPinB, "e1f1", best = "c8g4", afterBest = "c8g4", afterPv = "c8g4 f1e1 g4f3").explain(INACCURACY))
    }
}
