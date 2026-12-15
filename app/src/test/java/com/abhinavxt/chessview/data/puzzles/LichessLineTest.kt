package com.abhinavxt.chessview.data.puzzles

import com.abhinavxt.chessview.chess.Position
import org.junit.Assert.assertEquals
import org.junit.Test

class LichessLineTest {
    // Lichess page samples
    private val fen1 = "r6k/pp2r2p/4Rp1Q/3p4/8/1N1P2R1/PqP2bPP/7K b - - 0 24"
    private val m1 = "f2g3 e6e7 b2b1 b3c1 b1c1 h6c1".split(' ')
    private val fen2 = "5rk1/1p3ppp/pq3b2/8/8/1P1Q1N2/P4PPP/3R2K1 w - - 2 27"
    private val m2 = "d3d6 f8d8 d6d8 f6d8".split(' ')

    private fun fenAfter(fen: String, moves: List<String>, n: Int) = moves.take(n).fold(Position.fromFen(fen)) { p, m -> p.play(m) }.fen

    @Test fun startFenIsAfterOpponentMove() {
        assertEquals(Position.fromFen(fen1).play("f2g3").fen, startFen(fen1, m1[0]))
        assertEquals(true, Position.fromFen(startFen(fen1, m1[0])).whiteToMove)
    }

    @Test fun blackSolvesWhenWhiteMovedFirst() {
        // fen2 has White to move, so the opponent is White and Black solves.
        assertEquals(false, Position.fromFen(startFen(fen2, m2[0])).whiteToMove)
    }

    @Test fun correctMoveContinuesWithReply() {
        assertEquals(LineStep.Continue("b2b1"), step(fenAfter(fen1, m1, 1), m1, 1, "e6e7"))
    }

    @Test fun lastMoveSolves() {
        assertEquals(LineStep.Solved, step(fenAfter(fen1, m1, 5), m1, 5, "h6c1"))
    }

    @Test fun wrongMove() {
        assertEquals(LineStep.Wrong, step(fenAfter(fen1, m1, 1), m1, 1, "g3g4"))
    }

    @Test fun alternativeMateInOneSolves() {
        // Back-rank mate: Ra1 (b1a1) is listed, Rb8 (b1b8) also mates.
        val fen = "6k1/5ppp/8/8/8/8/5PPP/1R4K1 w - - 0 1"
        assertEquals(LineStep.Solved, step(fen, listOf("b1a1", "x"), 0, "b1b8"))
        assertEquals(LineStep.Solved, step(fen, listOf("b1b8"), 0, "b1b8"))
    }

    @Test fun illegalMoveIsWrong() {
        assertEquals(LineStep.Wrong, step(fenAfter(fen1, m1, 1), m1, 1, "a1a8"))
    }
}
