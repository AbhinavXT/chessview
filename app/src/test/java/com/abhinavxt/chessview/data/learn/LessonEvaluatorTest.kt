package com.abhinavxt.chessview.data.learn

import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.LessonDao
import com.abhinavxt.chessview.data.database.LessonFocusEntity
import com.abhinavxt.chessview.data.database.LessonResultEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LessonEvaluatorTest {
    private class FakeDao(val games: MutableList<GameEntity> = mutableListOf()) : LessonDao {
        val results = mutableListOf<LessonResultEntity>()
        val focus = mutableListOf<LessonFocusEntity>()
        override suspend fun upsertFocus(focus: LessonFocusEntity) { this.focus.removeAll { it.username == focus.username && it.lessonId == focus.lessonId }; this.focus += focus }
        override fun observeFocus(u: String): Flow<List<LessonFocusEntity>> = emptyFlow()
        override suspend fun focusOf(u: String) = focus.filter { it.username == u.lowercase() }
        override suspend fun deleteFocusOf(u: String) = TODO()
        override suspend fun upsertResults(results: List<LessonResultEntity>) {
            for (r in results) { this.results.removeAll { it.gameId == r.gameId && it.lessonId == r.lessonId && it.white == r.white }; this.results += r }
        }
        override suspend fun deleteResultsOfGame(gameId: Long) { results.removeAll { it.gameId == gameId } }
        override fun observeResultsOfGame(gameId: Long): Flow<List<LessonResultEntity>> = emptyFlow()
        override fun observeResults(u: String, lessonId: String): Flow<List<LessonResultEntity>> = emptyFlow()
        override fun observeResultsOf(u: String): Flow<List<LessonResultEntity>> = emptyFlow()
        override suspend fun resultsOfGame(gameId: Long) = results.filter { it.gameId == gameId }
        override suspend fun resultsFor(u: String, lessonId: String) = results.filter { r ->
            val g = games.first { it.id == r.gameId }
            r.lessonId == lessonId && (if (r.white) g.whiteUsername else g.blackUsername).lowercase() == u.lowercase()
        }
        override suspend fun gamesToEvaluate(version: Int, afterTime: Long, afterId: Long, limit: Int) = games
            .filter { it.endTime > afterTime || (it.endTime == afterTime && it.id > afterId) }
            .filter { g -> results.none { it.gameId == g.id && it.version >= version } }
            .sortedWith(compareBy({ it.endTime }, { it.id })).take(limit)
    }

    private fun game(id: Long, end: Long = id, white: String = "me", black: String = "opp") =
        inputOf(DEVELOPED)!!.game.copy(id = id, endTime = end, whiteUsername = white, blackUsername = black)

    private val rows = rowsOf(DEVELOPED)
    private val ok = LessonCheck { verdict(true, listOf(Evidence(0, true, "n")), "ok") }
    private fun evaluator(dao: LessonDao, tracked: Set<String>, checks: Map<LessonId, LessonCheck>, now: Long = 1000) =
        LessonEvaluator(dao, { rows }, { tracked }, now = { now }, checks = checks)

    @Test fun writesAResultPerLessonPerTrackedSide() = runTest {
        val dao = FakeDao(mutableListOf(game(1)))
        val checks = mapOf(LessonId.DEVELOP_CASTLE to ok, LessonId.NO_HANGING to ok)
        val e = evaluator(dao, setOf("me", "opp"), checks)
        assertTrue(e.evaluate(dao.games[0]).firstTime)
        assertEquals(4, dao.results.size)
        assertEquals(setOf(true, false), dao.results.map { it.white }.toSet())
        assertTrue(dao.results.all { it.version == LESSONS_VERSION && it.endTime == 1L })
        assertFalse(e.evaluate(dao.games[0]).firstTime)
        assertEquals(4, dao.results.size)
        val d2 = FakeDao(mutableListOf(game(1)))
        evaluator(d2, setOf("opp"), checks).evaluate(d2.games[0])
        assertEquals(setOf(false), d2.results.map { it.white }.toSet())
    }

    @Test fun reachingLearnAfterFlipsTheFocus() = runTest {
        val id = LessonId.DEVELOP_CASTLE
        val n = lesson(id).learnAfter
        val dao = FakeDao(MutableList(n) { game(it + 1L, 100L + it) })
        dao.focus += LessonFocusEntity("me", id.name, 50, true, null)
        val e = evaluator(dao, setOf("me"), mapOf(id to ok))
        for (i in 0 until n - 1) {
            val out = e.evaluate(dao.games[i])
            assertTrue(out.newlyLearned.isEmpty())
            assertEquals(id, out.verdicts.single().lesson)
        }
        assertTrue(dao.focus.single().active)
        assertEquals(listOf(id), e.evaluate(dao.games[n - 1]).newlyLearned)
        val f = dao.focus.single()
        assertFalse(f.active)
        assertEquals(1000L, f.learnedAt)
        assertTrue(e.evaluate(dao.games[n - 1]).newlyLearned.isEmpty()) // sticky
    }

    @Test fun aThrowingCheckerDoesNotStopTheOthers() = runTest {
        val dao = FakeDao(mutableListOf(game(1)))
        val logs = mutableListOf<String>()
        val checks = mapOf(LessonId.DEVELOP_CASTLE to LessonCheck { error("boom") }, LessonId.NO_HANGING to ok)
        LessonEvaluator(dao, { rows }, { setOf("me") }, log = { logs += it }, checks = checks).evaluate(dao.games[0])
        assertEquals(listOf("NO_HANGING"), dao.results.map { it.lessonId })
        assertEquals(1, logs.size)
    }

    @Test fun backfillIsResumableAndVersionDriven() = runTest {
        val dao = FakeDao(MutableList(5) { game(it + 1L) })
        var calls = 0
        val checks = mapOf(LessonId.DEVELOP_CASTLE to LessonCheck { calls++; if (calls == 3) error("boom") else ok.check(it) })
        val e = evaluator(dao, setOf("me"), checks)
        val b = LessonBackfill(dao, e, batch = 2)
        b.run()
        assertEquals(4, dao.results.size) // game 3's checker threw: no row, retried next time
        assertEquals(listOf(1L, 2L, 4L, 5L), dao.results.map { it.gameId })
        calls = 100
        b.run()
        assertEquals(5, dao.results.size)
        val before = calls
        b.run()
        assertEquals(before, calls) // nothing left
        dao.results.replaceAll { it.copy(version = LESSONS_VERSION - 1) }
        b.run()
        assertEquals(before + 5, calls)
        assertTrue(dao.results.all { it.version == LESSONS_VERSION })
    }

    @Test fun backfillNeverDeletesFocus() = runTest {
        val dao = FakeDao(mutableListOf(game(1, 10)))
        dao.focus += LessonFocusEntity("me", "DEVELOP_CASTLE", 50, true, null)
        LessonBackfill(dao, evaluator(dao, setOf("me"), mapOf(LessonId.DEVELOP_CASTLE to ok))).run()
        assertNotNull(dao.focus.single()) ; assertNull(dao.focus.single().learnedAt)
    }
}
