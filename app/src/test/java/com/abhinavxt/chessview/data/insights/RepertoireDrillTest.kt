package com.abhinavxt.chessview.data.insights

import com.abhinavxt.chessview.chess.START_FEN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RepertoireDrillTest {
    private fun tree(vararg games: Pair<List<String>, Outcome>) = OpeningTree().also { t ->
        games.forEachIndexed { i, (sans, o) -> t.add(i.toLong(), i.toLong(), o, sans) }
    }
    private val e4 = listOf("e4")

    @Test fun weightedPickFollowsFrequencies() {
        val t = tree(*Array(3) { listOf("e4") to Outcome.Win }, listOf("d4") to Outcome.Win)
        val kids = t.children(emptyList())
        val rnd = Random(42)
        val picks = List(4000) { pickReply(kids, rnd) }
        val e4Share = picks.count { it == "e4" } / 4000.0
        assertEquals(0.75, e4Share, 0.03)
        assertNull(pickReply(emptyList(), rnd))
    }

    @Test fun usualMoveIsMostPlayedTieAlphabetical() {
        val t = tree(listOf("e4") to Outcome.Win, listOf("e4") to Outcome.Win, listOf("d4") to Outcome.Win)
        assertEquals("e4", usualMove(t.children(emptyList())))
        val tie = tree(listOf("e4") to Outcome.Win, listOf("d4") to Outcome.Win)
        assertEquals("d4", usualMove(tie.children(emptyList())))
        assertNull(usualMove(emptyList()))
    }

    @Test fun judgesUsualOtherAndUnseen() {
        val t = tree(listOf("e4") to Outcome.Win, listOf("e4") to Outcome.Win, listOf("d4") to Outcome.Win)
        val kids = t.children(emptyList())
        assertEquals(DrillJudgement.Usual, judgeMove(START_FEN, kids, "e2e4"))
        assertEquals(DrillJudgement.Other("e4", 2, 3), judgeMove(START_FEN, kids, "d2d4"))
        assertEquals(DrillJudgement.Unseen, judgeMove(START_FEN, kids, "g1f3"))
        assertEquals(DrillJudgement.Unseen, judgeMove(START_FEN, emptyList(), "e2e4"))
    }

    @Test fun weakLineThreshold() {
        assertEquals(30, weakScorePercent(Wdl(wins = 2, draws = 2, losses = 6)))
        assertNull(weakScorePercent(Wdl(wins = 0, draws = 0, losses = 4))) // fewer than 5 games
        assertNull(weakScorePercent(Wdl(wins = 2, draws = 0, losses = 3))) // exactly 40%
        assertNull(weakScorePercent(Wdl(wins = 5, draws = 0, losses = 0)))
    }

    @Test fun endsAtLeafAndAtPlyCap() {
        val t = tree(e4 + "e5" to Outcome.Win)
        assertFalse(drillOver(t, e4))
        assertTrue(drillOver(t, listOf("e4", "e5")))
        assertTrue(drillOver(t, listOf("d4"))) // left the tree
        val capped = OpeningTree(maxPlies = 2).also { it.add(1, 1, Outcome.Win, listOf("e4", "e5", "Nf3")) }
        assertTrue(drillOver(capped, listOf("e4", "e5")))
    }

    @Test fun judgesCastlingPromotionAndDisambiguatedSan() {
        val castle = tree(listOf("O-O") to Outcome.Win).children(emptyList())
        assertEquals(DrillJudgement.Usual, judgeMove("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1", castle, "e1g1"))
        assertEquals(DrillJudgement.Unseen, judgeMove("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1", castle, "e1c1"))

        val promo = tree(listOf("a8=Q") to Outcome.Win).children(emptyList())
        val pf = "8/P6k/8/8/8/8/8/4K3 w - - 0 1"
        assertEquals(DrillJudgement.Usual, judgeMove(pf, promo, "a7a8q"))
        assertEquals(DrillJudgement.Unseen, judgeMove(pf, promo, "a7a8n"))

        val nd2 = tree(listOf("Nbd2") to Outcome.Win, listOf("Nbd2") to Outcome.Win, listOf("Nfd2") to Outcome.Win).children(emptyList())
        val nf = "4k3/8/8/8/8/5N2/8/1N2K3 w - - 0 1"
        assertEquals(DrillJudgement.Usual, judgeMove(nf, nd2, "b1d2"))
        assertEquals(DrillJudgement.Other("Nbd2", 2, 3), judgeMove(nf, nd2, "f3d2"))
    }
}
