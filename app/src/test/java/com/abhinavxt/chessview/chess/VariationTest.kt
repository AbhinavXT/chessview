package com.abhinavxt.chessview.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class VariationTest {
    private val base = START_FEN
    private val v0 = Variation(0, listOf("e2e4"), 0, LineSource.USER)

    @Test fun playAndUndo() {
        val v = v0.play("e7e5", base).play("g1f3", base)
        assertEquals(listOf("e2e4", "e7e5", "g1f3"), v.ucis)
        assertEquals(2, v.idx)
        assertEquals(listOf("e4", "e5", "Nf3"), v.sans(base))
        assertEquals(3, v.fens(base).size)
        assertEquals(0, v.step(-2).idx)
        assertEquals(-1, v.step(-9).idx)
        assertEquals(2, v.step(9).idx)
    }

    @Test fun differentMoveTruncates() {
        val v = v0.play("e7e5", base).play("g1f3", base).step(-1).play("f1c4", base)
        assertEquals(listOf("e2e4", "e7e5", "f1c4"), v.ucis)
        assertEquals(2, v.idx)
    }

    @Test fun sameNextMoveDoesNotFork() {
        val v = v0.play("e7e5", base).step(-1).play("e7e5", base)
        assertEquals(listOf("e2e4", "e7e5"), v.ucis)
        assertEquals(1, v.idx)
    }

    @Test fun userMoveTurnsEngineLineIntoUser() {
        val e = Variation(0, listOf("e2e4", "e7e5"), 0, LineSource.ENGINE_BEST)
        assertEquals(LineSource.ENGINE_BEST, e.play("e7e5", base).source)
        assertEquals(LineSource.USER, e.play("c7c5", base).source)
    }

    @Test fun fensStopAtIllegalMove() {
        val v = Variation(0, listOf("e2e4", "e2e4", "e7e5"), 0, LineSource.USER)
        assertEquals(1, v.fens(base).size)
    }

    @Test fun engineVariationCutsToLegalPrefixAndCap() {
        val pv = listOf("e2e4", "e7e5", "a1a8", "x")
        assertEquals(listOf("e2e4", "e7e5"), engineVariation(0, base, pv, LineSource.ENGINE_PV)!!.ucis)
        assertNull(engineVariation(0, base, listOf("e2e5"), LineSource.ENGINE_PV))
        val long = listOf("g1f3", "g8f6", "f3g1", "f6g8", "g1f3", "g8f6", "f3g1", "f6g8", "g1f3", "g8f6", "f3g1", "f6g8")
        val e = engineVariation(0, base, long, LineSource.ENGINE_PV)
        assertNotNull(e)
        assertEquals(MAX_ENGINE_PLIES, e!!.ucis.size)
        assertEquals(0, e.idx)
    }

    @Test fun mainlineOrVariationRouting() {
        val plies = replay(base, listOf("e4", "e5"))
        assertEquals(1 to null, mainlineOrVariation(plies, 0, null, "e2e4"))
        val (m, v) = mainlineOrVariation(plies, 0, null, "d2d4")
        assertNull(m)
        assertEquals(Variation(0, listOf("d2d4"), 0, LineSource.USER), v)
        assertNull(mainlineOrVariation(plies, 2, null, "g1f3").first) // final position: no game move
        assertEquals(listOf("d2d4", "d7d5"), mainlineOrVariation(plies, 0, v, "d7d5").second!!.ucis)
    }

    private val promoFen = "4k3/4P3/8/8/8/8/8/4K3 w - - 0 1".replace("4k3", "7k")

    @Test fun illegalMoveLeavesVariationUnchanged() {
        val v = Variation(0, listOf("e2e4"), 0, LineSource.USER)
        assertEquals(v, v.play("e7e5x", base))
        assertEquals(v, v.play("e2e4", base)) // white again: not legal for Black
        val p = Variation(0, emptyList(), -1, LineSource.USER)
        assertEquals(p, p.play("e7e8", promoFen)) // missing promotion letter
        assertEquals(listOf("e7e8q"), p.play("e7e8q", promoFen).ucis)
    }

    @Test fun promotionVsMainline() {
        val plies = listOf(Ply(0, promoFen, "e7e8n", "e8=N", promoFen))
        assertEquals(1 to null, mainlineOrVariation(plies, 0, null, "e7e8n"))
        val (m, v) = mainlineOrVariation(plies, 0, null, "e7e8q")
        assertNull(m)
        assertEquals(listOf("e7e8q"), v!!.ucis)
        assertEquals(0 to null, mainlineOrVariation(plies, 0, null, "e7e8")) // illegal: stays
    }
}
