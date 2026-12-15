package com.abhinavxt.chessview.ui.components

import com.abhinavxt.chessview.chess.sqIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoveInputTest {
    private val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
    private fun sq(n: String) = sqIndex(n)

    @Test fun selectThenMove() {
        val m = MoveInput(start)
        assertEquals(TapResult.Selected(sq("e2"), setOf(sq("e3"), sq("e4"))), m.tap(sq("e2")))
        assertEquals(TapResult.Move("e2e4"), m.tap(sq("e4")))
    }

    @Test fun reselectAndClear() {
        val m = MoveInput(start)
        m.tap(sq("e2"))
        assertEquals(TapResult.Selected(sq("g1"), setOf(sq("f3"), sq("h3"))), m.tap(sq("g1")))
        assertEquals(TapResult.Cleared, m.tap(sq("e5"))) // empty, not a target
        assertEquals(TapResult.Cleared, m.tap(sq("e7"))) // opponent piece
    }

    @Test fun tappingSelectedPieceDeselects() {
        val m = MoveInput(start)
        m.tap(sq("e2"))
        assertEquals(TapResult.Cleared, m.tap(sq("e2")))
        assertEquals(TapResult.Selected(sq("e2"), setOf(sq("e3"), sq("e4"))), m.tap(sq("e2")))
    }

    @Test fun illegalTargetIgnored() {
        val m = MoveInput(start)
        m.tap(sq("e2"))
        assertEquals(TapResult.Cleared, m.tap(sq("e5")))
        // selection is gone, so tapping a former target does nothing but clear
        assertEquals(TapResult.Cleared, m.tap(sq("e4")))
    }

    @Test fun castlingIsKingTwoSquares() {
        val m = MoveInput("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
        val r = m.tap(sq("e1")) as TapResult.Selected
        assertEquals(true, sq("g1") in r.targets && sq("c1") in r.targets)
        assertEquals(TapResult.Move("e1g1"), m.tap(sq("g1")))
    }

    @Test fun enPassant() {
        val m = MoveInput("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1")
        val r = m.tap(sq("e5")) as TapResult.Selected
        assertEquals(setOf(sq("e6"), sq("d6")), r.targets)
        assertEquals(TapResult.Move("e5d6"), m.tap(sq("d6")))
    }

    @Test fun promotionNeedsPiece() {
        val m = MoveInput("8/P6k/8/8/8/8/8/K7 w - - 0 1")
        m.tap(sq("a7"))
        assertEquals(TapResult.NeedsPromotion(sq("a7"), sq("a8")), m.tap(sq("a8")))
    }

    @Test fun otherSideNotSelectable() {
        assertEquals(TapResult.Cleared, MoveInput(start).tap(sq("e7")))
    }

    @Test fun flippedMapping() {
        assertEquals(0, squareAt(0, 0, false)) // a8 top-left
        assertEquals(63, squareAt(0, 0, true)) // h1 top-left when flipped
        assertEquals(sq("a1"), squareAt(0, 7, true))
        assertEquals(63, squareAtOffset(5f, 5f, 80f, true))
        assertEquals(0, squareAtOffset(5f, 5f, 80f, false))
        assertEquals(63, squareAtOffset(75f, 75f, 80f, false))
        assertNull(squareAtOffset(80f, 5f, 80f, false))
        assertNull(squareAtOffset(-1f, 5f, 80f, false))
    }
}
