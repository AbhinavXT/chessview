package com.abhinavxt.chessview.data.learn

import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.data.puzzles.META
import com.abhinavxt.chessview.data.puzzles.NAMES
import com.abhinavxt.chessview.data.puzzles.trainableThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentTest {
    private fun words(s: String) = s.trim().split(Regex("\\s+")).size

    @Test fun everyLessonIdHasExactlyOneEntry() {
        assertEquals(LessonId.entries.toSet(), LESSONS.map { it.id }.toSet())
        assertEquals(LessonId.entries.size, LESSONS.size)
    }

    @Test fun textIsPresentAndShort() {
        for (l in LESSONS) {
            assertTrue(l.id.name, l.title.isNotBlank() && l.rule.isNotBlank() && l.checkedHow.isNotBlank())
            assertTrue("${l.id} why", words(l.why) in 1..60)
            assertTrue("${l.id} how", l.how.size in 3..5 && l.how.all { it.isNotBlank() })
            assertTrue("${l.id} mistakes", l.mistakes.size >= 3 && l.mistakes.all { it.isNotBlank() })
            assertTrue("${l.id} practice", l.practice.isNotEmpty())
            assertTrue("${l.id} learnAfter", l.learnAfter > 0)
        }
    }

    @Test fun lichessThemesExist() {
        val known = NAMES.keys + META
        for (l in LESSONS) for (p in l.practice.filterIsInstance<Practice.LichessTheme>())
            assertTrue("${l.id}: ${p.theme}", p.theme in known)
        for (l in LESSONS) for (p in l.practice.filterIsInstance<Practice.LichessTheme>())
            assertEquals("${l.id}: ${p.theme} is not trainable", listOf(p.theme), trainableThemes(p.theme))
    }

    @Test fun exampleFensAreLegalAndMovesPlayable() {
        for (l in LESSONS) for (e in l.examples) {
            val pos = Position.fromFen(e.fen)
            val fields = e.fen.split(' ')
            assertEquals(e.fen, 1, fields[0].count { it == 'K' })
            assertEquals(e.fen, 1, fields[0].count { it == 'k' })
            assertTrue(e.fen, pos.legalMoves().isNotEmpty())
            // the side that just moved must not be left giving check: flip the turn and test
            val other = Position.fromFen(fields.toMutableList().also { it[1] = if (it[1] == "w") "b" else "w" }.joinToString(" "))
            assertFalse("${l.id}: opponent in check", other.isCheck())
            e.move?.let { assertTrue("${l.id}: $it", it in pos.legalMoves()) }
        }
    }

    @Test fun checkedLessonsAreAllFound() {
        for (id in CHECKS.keys) assertEquals(id, lesson(id).id)
    }
}
