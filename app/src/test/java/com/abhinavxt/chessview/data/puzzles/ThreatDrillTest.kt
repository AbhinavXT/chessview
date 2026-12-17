package com.abhinavxt.chessview.data.puzzles

import com.abhinavxt.chessview.data.database.LichessPuzzleEntity
import com.abhinavxt.chessview.data.database.PuzzleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreatDrillTest {
    private fun own(fen: String, cause: String? = "IGNORED_THREAT") = PuzzleEntity(
        1, 10, fen, "g1h1", "BLUNDER", 30.0, "g1f1", "g1f1", "", 0, cause = cause,
    )

    @Test fun mateThreat() {
        val item = ownThreatItem(own("r3k3/8/8/8/8/8/5PPP/6K1 w - - 0 1"))!!
        assertTrue(item.own); assertFalse(item.flipped)
        assertTrue(judgeThreatTap(item, "a8")); assertTrue(judgeThreatTap(item, "a1")); assertFalse(judgeThreatTap(item, "h2"))
        assertEquals("a8a1", item.move); assertTrue(item.reveal, item.reveal.contains("checkmate"))
    }

    @Test fun winPieceThreat() {
        val item = ownThreatItem(own("4k3/8/1b6/8/3N4/8/8/6K1 w - - 0 1", "LAST_MOVE_BLINDNESS"))!!
        assertEquals(setOf("b6", "d4"), item.answer)
        assertTrue(item.reveal, item.reveal.contains("winning your knight on d4"))
    }

    @Test fun forkThreatAsBlack() {
        // White to move; Black's ...Ne2+ would fork Kg1 and Rc1.
        val item = ownThreatItem(own("4k3/8/8/8/8/2n5/8/2R3K1 w - - 0 1"))!!
        assertEquals(setOf("c3", "e2", "g1", "c1"), item.answer)
        assertTrue(item.reveal, item.reveal.contains("fork of your king and your rook"))
        val black = ownThreatItem(own("6k1/8/8/8/3n4/8/1B6/4K3 b - - 0 1"))!! // Black to move; Bb2 threatens Bxd4
        assertTrue(black.flipped); assertEquals(setOf("b2", "d4"), black.answer)
    }

    @Test fun ownItemNeedsTheRightCauseAndAThreat() {
        assertNull(ownThreatItem(own("r3k3/8/8/8/8/8/5PPP/6K1 w - - 0 1", "HUNG_PIECE")))
        assertNull(ownThreatItem(own("r3k3/8/8/8/8/8/5PPP/6K1 w - - 0 1", null)))
        assertNull(ownThreatItem(own("4k3/8/8/8/8/8/4P3/4K3 w - - 0 1"))) // nothing threatened
        assertNull(ownThreatItem(own("not a fen")))
    }

    @Test fun lichessForkItem() {
        // White plays a3, then Black's ...Ne2+ forks Kg1 and Rc1; the viewer is White.
        val p = LichessPuzzleEntity("L1", "4k3/8/8/8/8/2n5/P7/2R3K1 w - - 0 1", "a2a3 c3e2", 1500, " fork short ")
        val item = lichessThreatItem(p)!!
        assertFalse(item.own); assertFalse(item.flipped)
        assertTrue(item.fen, item.fen.startsWith("4k3/8/8/8/8/P1n5/8/2R3K1 b"))
        assertEquals(setOf("c3", "e2", "g1", "c1"), item.answer)
        assertEquals("c3e2", item.move)
        assertTrue(item.reveal, item.reveal.contains("fork"))
    }

    @Test fun lichessItemRejectsShortOrBrokenLines() {
        assertNull(lichessThreatItem(LichessPuzzleEntity("L2", "4k3/8/8/8/8/2n5/P7/2R3K1 w - - 0 1", "a2a3", 1500, " fork ")))
        assertNull(lichessThreatItem(LichessPuzzleEntity("L3", "4k3/8/8/8/8/2n5/P7/2R3K1 w - - 0 1", "a2a3 e7e5", 1500, " fork ")))
        // quiet second move: no capture, check or fork
        assertNull(lichessThreatItem(LichessPuzzleEntity("L4", "4k3/8/8/8/8/2n5/P7/2R3K1 w - - 0 1", "a2a3 e8e7", 1500, " fork ")))
    }
}
