package com.abhinavxt.chessview.data.puzzles

import com.abhinavxt.chessview.data.database.PuzzleEntity
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PuzzleGroupsTest {
    private fun p(game: Long, kind: String? = null, phase: String? = null, box: Int = 0, dueAt: Long = 0, attempts: Int = 0, failures: Int = 0, cause: String? = null) =
        PuzzleEntity(game, 1, "f", "a2a3", "BLUNDER", 30.0, "e2e4", "e2e4", "", 0, attempts, failures, null, null, box, dueAt, kind, phase, cause)

    @Test fun themesIncludingNullAsOther() {
        val g = groupPuzzles(
            listOf(p(1, "MISSED_FORK"), p(2, null), p(3, null), p(4, "MISSED_FORK"), p(5, "MISSED_FORK"), p(6, "ALLOWS_MATE")),
            GroupBy.THEME, 100, { null },
        )
        assertEquals(listOf("Missed forks", "Allowed mate", "Other"), g.map { it.name })
        assertEquals(listOf(3, 1, 2), g.map { it.total })
    }

    @Test fun phasesDueAndSolved() {
        val g = groupPuzzles(
            listOf(
                p(1, phase = "ENDGAME", dueAt = 50, attempts = 1), p(2, phase = "ENDGAME", dueAt = 500, attempts = 2, failures = 1),
                p(3, phase = "ENDGAME", dueAt = 50), p(4, phase = "OPENING"),
            ),
            GroupBy.PHASE, 100, { null },
        )
        val end = g.first { it.name == "Endgame" }
        assertEquals(3, end.total); assertEquals(2, end.due); assertEquals(50, end.solvedPct)
        assertNull(g.first { it.name == "Opening" }.solvedPct)
        assertTrue(g.none { it.name == "Middlegame" })
    }

    @Test fun openingsTop8PlusOther() {
        // opening i has i+1 puzzles for i in 0..9, plus one game with no opening
        val ps = (0..9).flatMap { i -> List(i + 1) { p(i * 100L + it) } } + p(9999)
        val g = groupPuzzles(ps, GroupBy.OPENING, 0) { id -> if (id == 9999L) null else "Op${id / 100}" }
        assertEquals(9, g.size)
        assertEquals("Op9", g.first().name)
        assertEquals(OTHER_OPENINGS, g.last().name)
        assertEquals(1 + 2 + 1, g.last().total) // Op0, Op1, unknown
    }

    @Test fun sessionDueFirstThenPractice() {
        val ps = listOf(p(1, box = 2, dueAt = 5), p(2, box = 0, dueAt = 9), p(3, box = 0, dueAt = 3), p(4, box = 1, dueAt = 500), p(5, box = 0, dueAt = 400))
        val s = sessionFrom(ps, 100, 4)
        assertEquals(listOf(3L, 2L, 1L, 5L), s.map { it.gameId }) // due by box then dueAt, then practice
        assertEquals(5, sessionFrom(ps, 100, 10).size)
    }

    @Test fun recommendRanksAndWords() {
        val r = recommend(mapOf("MISSED_FORK" to 7, "ALLOWS_MATE" to 4, "HANGS_PIECE" to 4, "ALLOWS_FORK" to 2, "MISSED_PIN" to 1), mapOf("ENDGAME" to 9))
        assertEquals(listOf("endgame", "fork", "defensiveMove"), r.map { it.theme }) // ties: table order (ALLOWS_MATE first)
        assertEquals("9 of your recent mistakes were in the endgame", r[0].reason)
        assertEquals("You missed 7 forks in your recent games", r[1].reason)
        assertEquals("You allowed 4 mates in your recent games", r[2].reason)
        assertEquals("You missed 1 pin in your recent games", recommend(mapOf("MISSED_PIN" to 1)).single().reason)
    }

    @Test fun recommendEmpty() {
        assertTrue(recommend(emptyMap()).isEmpty())
    }

    @Test fun boostCapAndEffect() {
        assertEquals(1.0, boostFactor(0), 0.0); assertEquals(2.0, boostFactor(5), 0.0); assertEquals(3.0, boostFactor(100), 0.0)
        assertEquals(mapOf("fork" to 7, "defensiveMove" to 4), boostsOf(recommend(mapOf("MISSED_FORK" to 7, "ALLOWS_MATE" to 4))).filterKeys { it in setOf("fork", "defensiveMove") })
        val rnd = Random(1)
        val n = List(3000) { pickTheme(emptyMap(), listOf("fork", "pin"), rnd, mapOf("fork" to 100)) }.count { it == "fork" }
        assertTrue("fork should be about 75%: $n", n in 2100..2400)
    }

    @Test fun causeGroupsAndSummary() {
        val ps = listOf(p(1, cause = "LAST_MOVE_BLINDNESS"), p(2, cause = "LAST_MOVE_BLINDNESS"), p(3, cause = "HUNG_PIECE"), p(4, cause = null), p(5, cause = "UNKNOWN"))
        val g = groupPuzzles(ps, GroupBy.CAUSE, 100, { null })
        assertEquals(listOf("Last-move blindness", "Hung pieces", "Other"), g.map { it.name })
        assertEquals(listOf(2, 1, 2), g.map { it.total })
        assertEquals("Most common: Last-move blindness (2) · Hung pieces (1)", causeSummary(ps))
        assertNull(causeSummary(listOf(p(1))))
    }

    @Test fun recommendsByCause() {
        val r = recommend(emptyMap(), emptyMap(), mapOf("LAST_MOVE_BLINDNESS" to 11, "HUNG_PIECE" to 10, "POSITIONAL" to 20, "IGNORED_THREAT" to 4))
        assertEquals(listOf("defensiveMove", "hangingPiece"), r.map { it.theme }) // POSITIONAL has none; IGNORED_THREAT repeats defensiveMove
        assertEquals(listOf("defensiveMove", "intermezzo"), r[0].themes)
        assertEquals("Last-move blindness: 11 of your mistakes", r[0].reason)
    }
}
