package com.abhinavxt.chessview.data.learn

import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.LessonFocusEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutoAnalyseTest {
    private fun game(id: Long) = GameEntity(id, "u$id", "", id, "", "", "chess", true, "", "", "me", 0, "", "opp", 0, "", null, null, "", 0)
    private fun focus(active: Boolean = true, at: Long = 100, learned: Long? = null) = LessonFocusEntity("me", "DEVELOP_CASTLE", at, active, learned)
    private var asked: Pair<Long, Int>? = null
    private fun select(enabled: Boolean, focus: List<LessonFocusEntity>, rows: List<GameEntity>) = runBlocking {
        asked = null
        gamesToAutoAnalyse(enabled, focus) { s, n -> asked = s to n; rows }
    }

    @Test fun `switch off gives nothing and never queries`() {
        assertEquals(emptyList<GameEntity>(), select(false, listOf(focus()), listOf(game(1))))
        assertNull(asked)
    }

    @Test fun `no active focus gives nothing`() {
        assertEquals(emptyList<GameEntity>(), select(true, emptyList(), listOf(game(1))))
        assertEquals(emptyList<GameEntity>(), select(true, listOf(focus(active = false), focus(learned = 5)), listOf(game(1))))
    }

    @Test fun `already analysed games are left to the query filter and not returned`() {
        assertEquals(emptyList<GameEntity>(), select(true, listOf(focus()), emptyList()))
    }

    @Test fun `asks from the earliest activation and caps at five`() {
        val r = select(true, listOf(focus(at = 300), focus(at = 200)), (1L..8L).map(::game))
        assertEquals(200L to 5, asked)
        assertEquals(5, r.size)
    }

    @Test fun `note lists applicable lessons and opens at the first miss`() {
        val ok = ActiveVerdict("me", LessonId.DEVELOP_CASTLE, Verdict(true, true, emptyList(), ""))
        val bad = ActiveVerdict("me", LessonId.NO_HANGING, Verdict(true, false, listOf(Evidence(7, true, "x"), Evidence(23, false, "hung")), ""))
        val na = ActiveVerdict("me", LessonId.KING_ACTIVE, Verdict(false, false, emptyList(), "n/a"))
        val n = focusNote("rival", listOf(ok, bad, na))!!
        assertEquals("Focus check: vs rival", n.title)
        assertEquals("${LESSONS.first { it.id == LessonId.DEVELOP_CASTLE }.title} ✓, ${LESSONS.first { it.id == LessonId.NO_HANGING }.title} ✗", n.text)
        assertEquals(23, n.ply)
    }

    @Test fun `note is null when nothing applied`() {
        assertNull(focusNote("rival", listOf(ActiveVerdict("me", LessonId.KING_ACTIVE, Verdict(false, false, emptyList(), "")))))
    }
}
