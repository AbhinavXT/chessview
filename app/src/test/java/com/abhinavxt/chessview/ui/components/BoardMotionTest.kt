package com.abhinavxt.chessview.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BoardMotionTest {
    private val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

    @Test fun quietMove() {
        val m = detectMotion(start, "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1")!!
        assertEquals(listOf(Slide(52, 36, 'P')), m.slides)
        assertNull(m.captured)
    }

    @Test fun capture() {
        val m = detectMotion("4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1", "4k3/8/8/3P4/8/8/8/4K3 b - - 0 1")!!
        assertEquals(listOf(Slide(36, 27, 'P')), m.slides)
        assertEquals(27 to 'p', m.captured)
    }

    @Test fun castlingSlidesKingAndRook() {
        val m = detectMotion("4k3/8/8/8/8/8/8/4K2R w K - 0 1", "4k3/8/8/8/8/8/8/5RK1 b - - 1 1")!!
        assertEquals(listOf(Slide(60, 62, 'K'), Slide(63, 61, 'R')), m.slides)
    }

    @Test fun enPassantCapturesBesideTheTarget() {
        val m = detectMotion("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1", "4k3/8/3P4/8/8/8/8/4K3 b - - 0 1")
        assertEquals(listOf(Slide(28, 19, 'P')), m!!.slides)
        assertEquals(27 to 'p', m.captured)
    }

    @Test fun promotionSlidesThePawn() {
        val m = detectMotion("8/P3k3/8/8/8/8/8/4K3 w - - 0 1", "Q7/4k3/8/8/8/8/8/4K3 b - - 0 1")!!
        assertEquals(listOf(Slide(8, 0, 'P', 'Q')), m.slides)
    }

    @Test fun queenSideAndBlackCastling() {
        val w = detectMotion("4k3/8/8/8/8/8/8/R3K3 w Q - 0 1", "4k3/8/8/8/8/8/8/2KR4 b - - 1 1")!!
        assertEquals(listOf(Slide(60, 58, 'K'), Slide(56, 59, 'R')), w.slides)
        val b = detectMotion("r3k2r/8/8/8/8/8/8/4K3 b kq - 0 1", "2kr3r/8/8/8/8/8/8/4K3 w - - 1 2")!!
        assertEquals(listOf(Slide(4, 2, 'k'), Slide(0, 3, 'r')), b.slides)
        val bk = detectMotion("r3k2r/8/8/8/8/8/8/4K3 b kq - 0 1", "r4rk1/8/8/8/8/8/8/4K3 w - - 1 2")!!
        assertEquals(listOf(Slide(4, 6, 'k'), Slide(7, 5, 'r')), bk.slides)
    }

    @Test fun reverseQuietMove() {
        val m = detectMotion("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1", start)!!
        assertEquals(listOf(Slide(36, 52, 'P')), m.slides)
        assertNull(m.captured)
        assertEquals(true, m.reversed)
    }

    @Test fun reverseCaptureFadesPieceBackIn() {
        val m = detectMotion("4k3/8/8/3P4/8/8/8/4K3 b - - 0 1", "4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1")!!
        assertEquals(listOf(Slide(27, 36, 'P')), m.slides)
        assertEquals(27 to 'p', m.captured)
    }

    @Test fun reverseCastlingAndEnPassant() {
        val c = detectMotion("4k3/8/8/8/8/8/8/5RK1 b - - 1 1", "4k3/8/8/8/8/8/8/4K2R w K - 0 1")!!
        assertEquals(listOf(Slide(62, 60, 'K'), Slide(61, 63, 'R')), c.slides)
        val e = detectMotion("4k3/8/3P4/8/8/8/8/4K3 b - - 0 1", "4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1")!!
        assertEquals(listOf(Slide(19, 28, 'P')), e.slides)
        assertEquals(27 to 'p', e.captured)
    }

    @Test fun reversePromotionShowsPawnAtTheEnd() {
        val m = detectMotion("Q7/4k3/8/8/8/8/8/4K3 b - - 0 1", "8/P3k3/8/8/8/8/8/4K3 w - - 0 1")!!
        assertEquals(listOf(Slide(0, 8, 'Q', 'P')), m.slides)
    }

    @Test fun flippedArrowGeometryMirrorsTheBoard() {
        val (f, t) = arrowGeometry("e2e4", false, 80f)!!
        val (ff, ft) = arrowGeometry("e2e4", true, 80f)!!
        assertEquals(80f - f.x, ff.x, 0.001f)
        assertEquals(80f - t.y, ft.y, 0.001f)
    }

    @Test fun jumpsAndSamePositionSnap() {
        // two plies apart, both directions
        val afterE4E5 = "rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq e6 0 2"
        assertNull(detectMotion(start, afterE4E5))
        assertNull(detectMotion(afterE4E5, start))
        assertNull(detectMotion(start, start))
        assertNull(detectMotion(start, "garbage"))
        assertNull(detectMotion("garbage", start))
    }

    @Test fun checkedKing() {
        assertEquals(60, checkedKingSquare("4k3/8/8/8/8/8/4r3/4K3 w - - 0 1"))
        assertEquals(4, checkedKingSquare("4k3/8/8/8/8/8/4R3/4K3 b - - 0 1"))
        assertNull(checkedKingSquare(start))
        assertNull(checkedKingSquare("nonsense"))
    }

    @Test fun threePlyJumpToTheSamePlacementSnaps() {
        val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        val afterNg1 = "r1bqkbnr/pppppppp/2n5/8/8/8/PPPPPPPP/RNBQKBNR b KQkq - 3 2" // 1.Nf3 Nc6 2.Ng1
        org.junit.Assert.assertNull(detectMotion(afterNg1, start))
        org.junit.Assert.assertNull(detectMotion(start, afterNg1))
    }
}
