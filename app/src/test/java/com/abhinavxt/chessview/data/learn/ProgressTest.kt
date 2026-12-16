package com.abhinavxt.chessview.data.learn

import com.abhinavxt.chessview.data.database.LessonFocusEntity
import com.abhinavxt.chessview.data.database.LessonResultEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressTest {
    private fun r(game: Long, ok: Boolean, applicable: Boolean = true, lesson: String = "NO_HANGING") =
        LessonResultEntity(game, lesson, true, applicable, ok, "", "", 1, game * 10) // endTime = game * 10
    private fun focus(at: Long = 0, id: String = "NO_HANGING", active: Boolean = true) = LessonFocusEntity("a", id, at, active, null)

    @Test fun streakCountsConsecutiveSuccessesNewestFirstAndSkipsNotApplicable() {
        val rs = listOf(r(1, false), r(2, true), r(3, true, applicable = false), r(4, true))
        val p = progress(rs, focus(), 3)
        assertEquals(2, p.streak)
        assertFalse(p.learned)
        assertEquals(listOf(4L, 2L, 1L), p.recent.map { it.gameId })
    }

    @Test fun learnedAtThresholdAndOnlyGamesAfterActivationCount() {
        val rs = (1L..5L).map { r(it, true) }
        assertTrue(progress(rs, focus(at = 0), 5).learned)
        val late = progress(rs, focus(at = 20), 5) // games 3..5 end after 20
        assertEquals(3, late.streak); assertFalse(late.learned)
        assertEquals(3, late.sinceTotal); assertEquals(2, late.beforeTotal)
    }

    @Test fun baselineIsLastTwentyBeforeActivation() {
        val rs = (1L..30L).map { r(it, it % 2 == 0L) }
        val p = progress(rs, focus(at = 300), 5)
        assertEquals(20, p.beforeTotal); assertEquals(10, p.beforeRight); assertEquals(0, p.sinceTotal)
        assertEquals(10, p.recent.size)
    }

    @Test fun noFocusMeansNoStreak() {
        val p = progress((1L..5L).map { r(it, true) }, null, 3)
        assertEquals(0, p.streak); assertFalse(p.learned); assertEquals(5, p.beforeTotal)
    }

    @Test fun slippingNeedsLearnedAndTwoWrongInLastFive() {
        // newest first: wrong, right, wrong, then 3 more right -> streak is 0, so not learned, not slipping
        assertFalse(progress(listOf(r(1, true), r(2, true), r(3, true), r(4, false), r(5, true), r(6, false)), focus(), 3).slipping)
        // learned from the games before, then 2 recent wrongs: streak 0 -> learned false. Slipping only while streak >= learnAfter, so with learnAfter 1:
        val p = progress(listOf(r(1, false), r(2, true), r(3, false), r(4, true)), focus(), 1)
        assertTrue(p.learned); assertTrue(p.slipping)
        assertFalse(progress(listOf(r(1, true), r(2, true), r(3, true)), focus(), 1).slipping)
    }

    @Test fun suggestRanksByWrongCountWithTacticsWeightedAndSkipsActive() {
        val areas = mapOf("NO_HANGING" to Area.TACTICS, "DEVELOP_CASTLE" to Area.OPENING, "CLOCK_RESERVE" to Area.TACTICS)
        val rs = (1L..10L).flatMap { g ->
            listOf(r(g, g > 6, lesson = "NO_HANGING"), r(g, g > 4, lesson = "DEVELOP_CASTLE"), r(g, g > 8, lesson = "CLOCK_RESERVE"))
        } // wrong: NO_HANGING 6 (x1.5 = 9), DEVELOP_CASTLE 4, CLOCK_RESERVE 8 (x1.5 = 12)
        assertEquals(listOf("CLOCK_RESERVE", "NO_HANGING", "DEVELOP_CASTLE"), suggest(rs, emptyList(), areas).map { it.lessonId })
        assertEquals(listOf("NO_HANGING", "DEVELOP_CASTLE"), suggest(rs, listOf(focus(id = "CLOCK_RESERVE")), areas).map { it.lessonId })
        assertEquals("Wrong in 4 of your last 10 games.", suggest(rs, emptyList(), areas).last().reason)
    }

    @Test fun suggestIgnoresTooFewApplicableAndOldGames() {
        val areas = mapOf("NO_HANGING" to Area.TACTICS)
        assertEquals(0, suggest(listOf(r(1, false), r(2, false)), emptyList(), areas).size)
        val old = (1L..40L).map { r(it, it > 10) } // the 10 oldest wrong games fall outside the last 30
        assertEquals(0, suggest(old, emptyList(), areas).size)
    }

    @Test fun learnedIsStickyAndSlippingAfterTwoMisses() {
        val f = focus().copy(learnedAt = 100, active = false)
        val rs = (1L..5L).map { r(it, true) } + listOf(r(6, false), r(7, false))
        val p = progress(rs, f, 5)
        assertEquals(0, p.streak); assertTrue(p.learned); assertTrue(p.slipping)
        assertFalse(progress(rs, focus(), 5).learned) // never marked learned and no streak
    }

    @Test fun suggestSkipsLearnedLessons() {
        val areas = mapOf("NO_HANGING" to Area.TACTICS)
        val rs = (1L..5L).map { r(it, false) }
        assertEquals(1, suggest(rs, emptyList(), areas).size)
        assertEquals(0, suggest(rs, listOf(focus(active = false).copy(learnedAt = 5)), areas).size)
    }
}
