package com.abhinavxt.chessview.data.learn

import com.abhinavxt.chessview.data.analysis.Classification
import com.abhinavxt.chessview.data.insights.OpeningTree
import com.abhinavxt.chessview.data.insights.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpeningRepertoireChecksTest {
    private val clean = CHECKS.getValue(LessonId.CLEAN_OPENING)
    private val rep = CHECKS.getValue(LessonId.REPERTOIRE)

    private val twelve = DEVELOPED + "Nc3 Bb8 Na4 Ba7".split(' ')

    private fun tree(vararg games: String, times: Int = 3) = OpeningTree().also { t ->
        games.forEach { g -> repeat(times) { t.add(it + 1L, it.toLong(), Outcome.Win, g.split(' ')) } }
    }

    private fun withTree(i: LessonInput, t: OpeningTree?) =
        LessonInput(i.game, i.rows, i.white, i.outcome, i.endReason, i.summary, i.cls, i.clocks, i.spent, i.baseSecs, t)

    // ---- CLEAN_OPENING ----

    @Test fun cleanOpeningRightForBothColours() {
        for (white in listOf(true, false)) {
            val v = clean.check(inputOf(twelve, white = white)!!)
            assertTrue(v.toString(), v.applicable && v.success)
            assertEquals("✓ No mistakes in your first 12 moves.", v.message)
        }
    }

    @Test fun cleanOpeningWrongForBothColours() {
        // White's 9th move is row 16, Black's 9th is row 17: the eval falls after the tracked side's move.
        val w = clean.check(inputOf(twelve, white = true, cp = { if (it >= 17) -500 else 0 })!!)
        assertTrue(w.toString(), w.applicable && !w.success)
        assertEquals(listOf(16), w.evidence.map { it.ply })
        assertTrue(w.message, w.message.startsWith("✗ 9. Bg4??") || w.message.startsWith("✗ 9."))
        val b = clean.check(inputOf(twelve, white = false, cp = { if (it >= 18) 500 else 0 })!!)
        assertTrue(b.toString(), b.applicable && !b.success)
        assertEquals(listOf(17), b.evidence.map { it.ply })
        assertTrue(b.message, b.message.startsWith("✗ 9... "))
    }

    @Test fun cleanOpeningIgnoresABadMoveAfterMoveTwelve() {
        val v = clean.check(inputOf(twelve + "Nc3 Bb8".split(' '), cp = { if (it >= 25) -500 else 0 })!!)
        assertTrue(v.applicable && v.success)
    }

    @Test fun cleanOpeningNotApplicableInAShortCleanGame() {
        assertFalse(clean.check(inputOf(DEVELOPED)!!).applicable)
    }

    @Test fun cleanOpeningAppliesToAShortGameWithABadMove() {
        val v = clean.check(inputOf(DEVELOPED.take(10), cp = { if (it >= 7) -500 else 0 })!!)
        assertTrue(v.applicable && !v.success)
    }

    @Test fun cleanOpeningNamesWhereTheBookEnded() {
        val i = inputOf(twelve, cp = { if (it >= 17) -500 else 0 })!!
        val booked = LessonInput(i.game, i.rows, true, i.outcome, i.endReason, i.summary,
            i.cls.mapIndexed { r, c -> if (r < 6) Classification.BOOK else c }, i.clocks, i.spent, i.baseSecs)
        val v = clean.check(booked)
        assertTrue(v.message, v.message.startsWith("✗ You left the book at 4. O-O; 9. "))
        assertEquals(listOf(false, true), v.evidence.map { it.good })
        assertEquals(6, v.evidence.last().ply)
    }

    @Test fun cleanOpeningStillStoresAResultWhenTheHeadersAreMalformed() {
        val i = inputOf(twelve, cp = { if (it >= 17) -500 else 0 })!!
        val game = i.game.copy(pgn = "[ECOUrl \"https://x/openings/\n[ECO \n" + i.game.pgn)
        val v = clean.check(LessonInput(game, i.rows, true, i.outcome, i.endReason, i.summary, i.cls, i.clocks, i.spent, i.baseSecs))
        assertTrue(v.toString(), v.applicable && !v.success)
        assertFalse(v.message, v.message.contains("("))
    }

    // ---- REPERTOIRE ----

    @Test fun repertoireRightWhenIPlayMyUsualMoves() {
        val t = tree("e4 e5 Nf3 Nc6 Bc4 Bc5")
        for (white in listOf(true, false)) {
            val v = rep.check(withTree(inputOf(DEVELOPED, white = white)!!, t))
            assertTrue(v.toString(), v.applicable && v.success)
            assertTrue(v.message, v.message.startsWith("✓ You played your usual move in all "))
            assertTrue(v.evidence.single().good)
        }
    }

    @Test fun repertoireWrongWhenIDeviate() {
        val t = tree("e4 e5 Nf3 Nc6 Bc4 Bc5")
        val v = rep.check(withTree(inputOf(SHUFFLED)!!, t)) // 3. a3 instead of Bc4
        assertTrue(v.applicable && !v.success)
        assertEquals("✗ 3. a3 instead of your usual Bc4 (3 of 3 games); the engine was fine with it.", v.message)
        assertEquals(listOf(Evidence(4, false, "Left your usual move: the engine was fine with it")), v.evidence)
    }

    @Test fun repertoireWrongForBlackToo() {
        val t = tree("e4 e5 Nf3 Nc6 Bc4 Nf6")
        val v = rep.check(withTree(inputOf(DEVELOPED, white = false)!!, t)) // 3... Bc5 instead of Nf6
        assertTrue(v.toString(), v.applicable && !v.success)
        assertTrue(v.message, v.message.startsWith("✗ 3... Bc5 instead of your usual Nf6 (3 of 3 games)"))
    }

    @Test fun repertoireNamesTheEnginesVerdictOnTheDeviation() {
        val t = tree("e4 e5 Nf3 Nc6 Bc4 Bc5")
        // White's 3rd move is row 4; the eval falls after it.
        val v = rep.check(withTree(inputOf(SHUFFLED, cp = { if (it >= 5) -500 else 0 })!!, t))
        assertTrue(v.message, v.message.endsWith("it was a Blunder."))
    }

    @Test fun repertoireStopsWhenTheOpponentLeavesMyGames() {
        val t = tree("e4 e5 Nf3 Nc6 Bb5 a6")
        val v = rep.check(withTree(inputOf("e4 e5 Nf3 d6 a3 Nf6".split(' '))!!, t)) // ...d6 is new: a3 is not judged
        assertTrue(v.toString(), v.applicable && v.success)
        assertTrue(v.message, v.message.contains("all 2 positions"))
    }

    @Test fun repertoireNeedsThreeGamesAndATopShare() {
        val g = inputOf(DEVELOPED)!!
        assertFalse(rep.check(withTree(g, tree("e4 e5 Nf3 Nc6", times = 2))).applicable)
        assertFalse(rep.check(withTree(g, null)).applicable)
        assertFalse(rep.check(withTree(g, OpeningTree())).applicable)
        // 2 of 4 is 50%, under 60%: not a settled move
        val split = OpeningTree().also { t ->
            repeat(2) { t.add(it + 1L, 1, Outcome.Win, "e4 e5".split(' ')) }
            repeat(2) { t.add(it + 5L, 1, Outcome.Win, "d4 d5".split(' ')) }
        }
        assertFalse(rep.check(withTree(g, split)).applicable)
    }

    @Test fun repertoireOnlyLooksAtTheFirstEightMoves() {
        val t = tree("e4 e5 Nf3 Nc6 Bc4 Bc5 O-O Nf6 d3 d6 Nc3 O-O Bg5 h6 Bh4 Bg4 a3 Ba7 Na4 a6", "e4 e5 Nf3 Nc6 Bc4 Bc5 O-O Nf6 d3 d6 Nc3 O-O Bg5 h6 Bh4 Bg4 b3 Ba7")
        val v = rep.check(withTree(inputOf(DEVELOPED)!!, t))
        assertTrue(v.toString(), v.applicable && v.success) // move 9 differs but is beyond move 8
    }
}
