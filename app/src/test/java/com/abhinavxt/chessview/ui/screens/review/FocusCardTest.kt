package com.abhinavxt.chessview.ui.screens.review

import com.abhinavxt.chessview.data.database.LessonFocusEntity
import com.abhinavxt.chessview.data.database.LessonResultEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusCardTest {
    private fun res(game: Long, lesson: String, ok: Boolean, applicable: Boolean = true, ev: String = "", msg: String = "m", t: Long = game) =
        LessonResultEntity(game, lesson, true, applicable, ok, ev, msg, 1, t)
    private fun foc(lesson: String, active: Boolean = true, learned: Long? = null) = LessonFocusEntity("me", lesson, 0, active, learned)
    private fun ui(focus: List<LessonFocusEntity>, rs: List<LessonResultEntity>, analysed: Boolean = true) =
        focusCardUi(5, focus, rs, analysed, { "m$it" }, { it == 10 })

    @Test fun noFocusAndNothingWrongHidesCard() = assertNull(ui(emptyList(), listOf(res(5, "DEVELOP_CASTLE", true))))

    @Test fun wrongRowHasChipsAndRetryOnlyWhenRetryable() {
        val c = ui(listOf(foc("DEVELOP_CASTLE")), listOf(res(5, "DEVELOP_CASTLE", false, ev = "10|0|a\n12|0|b", msg = "bad")))!!
        val r = c.rows.single()
        assertEquals(FocusVerdict.WRONG, r.verdict)
        assertEquals(listOf(FocusChip(10, "m10", true), FocusChip(12, "m12", false)), r.chips)
        assertEquals("Streak 0 of 5", r.progress.replace(Regex("of \\d+"), "of 5"))
    }

    @Test fun rightAndDidNotComeUp() {
        val c = ui(listOf(foc("DEVELOP_CASTLE"), foc("NO_HANGING")), listOf(res(5, "DEVELOP_CASTLE", true), res(5, "NO_HANGING", true, applicable = false)))!!
        assertEquals(listOf(FocusVerdict.RIGHT, FocusVerdict.NONE), c.rows.map { it.verdict })
        assertTrue(c.rows[0].progress.startsWith("Streak 1"))
    }

    @Test fun nonFocusWrongBecomesAlsoLine() {
        val c = ui(emptyList(), listOf(res(5, "NO_HANGING", false, msg = "You hung a piece.")))!!
        assertEquals("Also: You hung a piece.", c.also)
        assertTrue(c.rows.isEmpty())
    }

    @Test fun pendingBeforeAnalysis() {
        val c = ui(listOf(foc("DEVELOP_CASTLE")), emptyList(), analysed = false)!!
        assertEquals("Your focus will be checked when the analysis finishes.", c.pending)
    }

    @Test fun analysedWithoutRowsIsChecking() {
        val c = ui(listOf(foc("DEVELOP_CASTLE")), emptyList(), analysed = true)!!
        assertEquals("Checking this game…", c.pending)
        assertTrue(c.rows.isEmpty())
    }

    @Test fun learnedRowsOnlyWhenApplicableAndCapped() {
        val ids = listOf("DEVELOP_CASTLE", "NO_HANGING", "CLOCK_RESERVE")
        val c = ui(ids.map { foc(it, active = false, learned = 1) }, ids.map { res(5, it, true) } + res(4, "NO_HANGING", true))!!
        assertEquals(2, c.rows.size)
        assertEquals("Learned", c.rows[0].progress)
    }
}
