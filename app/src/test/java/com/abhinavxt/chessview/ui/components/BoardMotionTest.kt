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
        assertEquals(listOf(Slide(8, 0, 'P')), m.slides)
    }

    @Test fun jumpsAndSamePositionSnap() {
        assertNull(detectMotion(start, "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1".replace("pppppppp", "pppp1ppp")))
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
}
