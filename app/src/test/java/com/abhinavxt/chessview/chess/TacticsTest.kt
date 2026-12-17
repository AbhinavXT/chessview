package com.abhinavxt.chessview.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TacticsTest {
    private fun pos(fen: String) = Position.fromFen(fen)

    @Test fun materialCounts() {
        assertEquals(39, material(Position.START, true))
        assertEquals(39, material(Position.START, false))
        assertEquals(0, material(pos("4k3/8/8/8/8/8/8/4K3 w - - 0 1"), true))
    }

    @Test fun hanging() = listOf(
        // fen, square, expected
        Triple("4k3/1b6/8/8/8/5N2/8/4K3 w - - 0 1", "f3", true), // attacked by bishop, undefended
        Triple("4k3/1b6/8/8/8/5N2/6P1/4K3 w - - 0 1", "f3", false), // defended, equal-value attacker
        Triple("4k3/8/8/8/4p3/5N2/6P1/4K3 w - - 0 1", "f3", true), // defended but attacked by a pawn
        Triple("4k3/8/8/8/8/5N2/8/4K3 w - - 0 1", "f3", false), // not attacked
        Triple("4k3/8/8/8/8/8/8/4K3 w - - 0 1", "e4", false), // empty
        Triple("4k3/8/8/8/8/8/4q3/4K3 w - - 0 1", "e2", true), // queen attacked by the king, undefended
        Triple("4r1k1/8/8/8/8/8/4q3/3QK3 w - - 0 1", "e2", false), // queen defended by the rook, attackers not cheaper
        Triple("4k3/8/8/8/8/4b3/8/4K3 w - - 0 1", "e1", false), // kings are never hanging
    ).forEach { (fen, sq, want) -> assertEquals("$sq in $fen", want, isHanging(pos(fen), sq)) }

    @Test fun forkPositives() {
        // Knight fork of king and rook, white then black.
        assertEquals(listOf("e8", "a8"), forkTargets(pos("r3k3/8/4N3/8/8/8/8/4K3 w - - 0 1"), "e6c7"))
        assertEquals(listOf("e1", "a1"), forkTargets(pos("4k3/8/8/8/8/4n3/8/R3K3 b - - 0 1"), "e3c2"))
        // Pawn fork of a bishop and a knight (the pawn is defended).
        assertEquals(listOf("d6", "f6"), forkTargets(pos("6k1/8/3b1n2/8/3PP3/8/8/6K1 w - - 0 1"), "e4e5"))
    }

    @Test fun forkNegatives() {
        // Two defended pawns are not worth a fork.
        assertEquals(emptyList<String>(), forkTargets(pos("6k1/1p1p4/p3p3/3N4/8/8/8/6K1 w - - 0 1"), "d5c7"))
        // Only one target.
        assertEquals(listOf("e8"), forkTargets(pos("4k3/8/4N3/8/8/8/8/4K3 w - - 0 1"), "e6c7"))
        // The forking knight (with check) can be taken by the queen.
        assertEquals(emptyList<String>(), forkTargets(pos("r3k3/3q4/4N3/8/8/8/8/4K3 w - - 0 1"), "e6c7"))
        // Illegal move and king moves give nothing.
        assertEquals(emptyList<String>(), forkTargets(pos("r3k3/8/4N3/8/8/8/8/4K3 w - - 0 1"), "e6e7"))
        assertEquals(emptyList<String>(), forkTargets(pos("r3k3/8/8/8/8/8/8/4K3 w - - 0 1"), "e1e2"))
    }

    @Test fun swing() {
        val fen = "4r1k1/8/8/4p3/8/6B1/8/4R1K1 w - - 0 1"
        assertEquals(1, materialSwing(fen, listOf("e1e5", "e8e5"), 4)) // Rxe5 Rxe5: the last capture may be answered, not counted
        assertEquals(-4, materialSwing(fen, listOf("e1e5", "e8e5", "g1f1"), 4)) // ... Kf1: now it is known to stand
        assertEquals(1, materialSwing(fen, listOf("e1e5", "e8e5", "g3e5"), 4)) // ... Bxe5
        assertEquals(1, materialSwing(fen, listOf("e1e5"), 4)) // one-ply line
        assertEquals(1, materialSwing(fen, listOf("e1e5", "e8e5", "g3e5", "g8f8", "e5d4"), 4)) // 4 plies on a longer line backs off to 3
        assertNull(materialSwing(fen, listOf("e1e9"), 4)) // illegal
        assertNull(materialSwing(fen, emptyList(), 4))
        assertNull(materialSwing(fen, listOf("a1a2"), 4))
    }

    @Test fun capturedByCountsBothSides() {
        val fen = "4r1k1/8/8/4p3/8/6B1/8/4R1K1 w - - 0 1"
        assertEquals(listOf('R') to listOf('P'), capturedBy(fen, listOf("e1e5", "e8e5", "g1f1"), 4)) // Rxe5 Rxe5 Kf1
        assertEquals(emptyList<Char>() to listOf('P'), capturedBy(fen, listOf("e1e5", "e8e5"), 4)) // backs off: last capture not counted
        assertEquals(emptyList<Char>() to emptyList<Char>(), capturedBy(fen, listOf("e1e9"), 4))
    }

    @Test fun capturedByEnPassantPromotionAndBlackFirst() {
        assertEquals(emptyList<Char>() to listOf('P'), capturedBy("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1", listOf("e5d6", "e8d8", "e1e2"), 3))
        assertEquals(emptyList<Char>() to listOf('R'), capturedBy("r3k3/1P6/8/8/8/8/8/4K3 w - - 0 1", listOf("b7a8q", "e8d7", "e1e2"), 3))
        assertEquals(listOf('P') to listOf('R'), capturedBy("4k3/8/8/8/3p4/4R3/4K3/8 b - - 0 1", listOf("d4e3", "e2e3", "e8d8"), 3))
    }

    @Test fun swingForBlack() {
        assertEquals(-4, materialSwing("4r1k1/8/6b1/8/4P3/8/8/4R1K1 b - - 0 1", listOf("e8e4", "e1e4", "g8f8"), 4))
    }

    private fun pins(fen: String, white: Boolean) = absolutePins(pos(fen), white).map { it.pinned + "<" + it.pinner }

    @Test fun absolutePinDetection() {
        assertEquals(listOf("d2<b4"), pins("4k3/8/8/8/1b6/8/3N4/4K3 w - - 0 1", true)) // bishop
        assertEquals(listOf("e3<e8"), pins("4r1k1/8/8/8/8/4N3/8/4K3 w - - 0 1", true)) // rook
        assertEquals(listOf("d2<a5"), pins("4k3/8/8/q7/8/8/3B4/4K3 w - - 0 1", true)) // queen
        assertEquals(listOf("e6<e1"), pins("4k3/8/4n3/8/8/8/8/4R1K1 b - - 0 1", false)) // black piece pinned
        assertEquals(emptyList<String>(), pins("4r1k1/8/8/8/4N3/4B3/8/4K3 w - - 0 1", true)) // two pieces in between
        assertEquals(emptyList<String>(), pins("4r1k1/8/8/8/4n3/4B3/8/4K3 w - - 0 1", true)) // only one own piece, rook blocked by an enemy knight
        assertEquals(emptyList<String>(), pins("4k3/8/8/8/1r6/8/3N4/4K3 w - - 0 1", true)) // rook does not pin diagonally
    }

    @Test fun pinnedAttackerDoesNotAttack() {
        assertEquals(true, isHanging(pos("4k3/8/4n3/8/3Q4/8/8/6K1 w - - 0 1"), "d4"))
        assertEquals(false, isHanging(pos("4k3/8/4n3/8/3Q4/8/8/4R1K1 w - - 0 1"), "d4")) // knight pinned by the rook
    }

    @Test fun pinnedDefenderDoesNotDefend() {
        assertEquals(false, isHanging(pos("3r2k1/8/8/3N4/4B3/8/8/4K3 w - - 0 1"), "d5"))
        assertEquals(true, isHanging(pos("3rr1k1/8/8/3N4/4B3/8/8/4K3 w - - 0 1"), "d5")) // bishop pinned by Re8
    }

    @Test fun pinnedPieceMayCaptureAlongThePin() {
        assertEquals(true, isHanging(pos("4r1k1/8/8/8/8/8/4R3/4K3 w - - 0 1"), "e8")) // pinned Re2 can take the pinner
    }

    @Test fun pinnedForkerDoesNotAttackOffLine() {
        // Re4-e5 stays on the pin line, so it no longer attacks the queens on b5 and h5.
        assertEquals(emptyList<String>(), forkTargets(pos("4rk2/8/8/1q5q/3PR3/8/8/4K3 w - - 0 1"), "e4e5"))
    }

    @Test fun newPinWithDiscoveredCheckIgnored() {
        assertEquals(emptyList<Pin>(), newPins(pos("4k3/8/2n5/8/8/8/4B3/4R1K1 w - - 0 1"), "e2b5"))
    }

    @Test fun newPinsFound() {
        assertEquals(listOf("c6"), newPins(pos("4k3/8/2n5/8/8/8/8/4KB2 w - - 0 1"), "f1b5").map { it.pinned })
        assertEquals(emptyList<Pin>(), newPins(pos("4k3/3n4/2n5/8/8/8/8/4KB2 w - - 0 1"), "f1b5")) // two pieces in between
        assertEquals(emptyList<Pin>(), newPins(pos("4k3/8/p1n5/8/8/8/8/4KB2 w - - 0 1"), "f1b5")) // pinner can be taken
    }

    private fun queenPins(fen: String, white: Boolean) = relativePins(pos(fen), white).map { it.pinned + "<" + it.pinner }

    @Test fun relativePinDetection() {
        assertEquals(listOf("f6<g5"), queenPins("3qk3/8/5n2/6B1/8/8/8/6K1 b - - 0 1", false)) // bishop
        assertEquals(listOf("d5<d1"), queenPins("3q2k1/8/8/3n4/8/8/8/3R2K1 b - - 0 1", false)) // rook along the file
        assertEquals(emptyList<String>(), queenPins("3q2k1/8/8/3n4/8/8/8/3Q2K1 b - - 0 1", false)) // queen pinner
        assertEquals(emptyList<String>(), queenPins("3q2k1/8/8/3q4/8/8/8/3R2K1 b - - 0 1", false)) // pinned piece is a queen
        assertEquals(emptyList<String>(), queenPins("3q2k1/8/8/3n4/3n4/8/8/3R2K1 b - - 0 1", false)) // two pieces in between
        assertEquals(emptyList<String>(), queenPins("3q2k1/8/8/3n4/8/8/8/3B2K1 b - - 0 1", false)) // bishop does not pin along a file
        assertEquals(emptyList<String>(), queenPins("3q2k1/8/8/3n4/8/8/8/3R2K1 w - - 0 1", true)) // wrong colour
    }

    @Test fun newQueenPinsFound() {
        assertEquals(listOf("f6"), newQueenPins(pos("3qk3/8/5n2/8/8/8/8/2B3K1 w - - 0 1"), "c1g5").map { it.pinned })
        assertEquals(emptyList<Pin>(), newQueenPins(pos("3qk3/8/5n2/8/8/8/8/2B3K1 w - - 0 1"), "c1f4")) // no pin
        assertEquals(emptyList<Pin>(), newQueenPins(pos("3qk3/8/5n1p/8/8/8/8/2B3K1 w - - 0 1"), "c1g5")) // pinner can be taken by the h6 pawn
    }
}
