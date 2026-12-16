package com.abhinavxt.chessview.ui.viewmodel

import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.GamePlayers
import com.abhinavxt.chessview.data.database.LessonDao
import com.abhinavxt.chessview.data.database.LessonFocusEntity
import com.abhinavxt.chessview.data.database.LessonResultEntity
import com.abhinavxt.chessview.data.learn.LessonId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LearnViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private class FakeDao : LessonDao {
        val focus = MutableStateFlow<List<LessonFocusEntity>>(emptyList())
        val results = MutableStateFlow<List<LessonResultEntity>>(emptyList())
        override suspend fun upsertFocus(focus: LessonFocusEntity) { this.focus.value = this.focus.value.filterNot { it.lessonId == focus.lessonId } + focus }
        override suspend fun markLearned(u: String, lessonId: String, at: Long) = TODO()
        override suspend fun setActive(u: String, lessonId: String, active: Boolean): Int {
            focus.value = focus.value.map { if (it.lessonId == lessonId && it.learnedAt == null) it.copy(active = active) else it }; return 1
        }
        override suspend fun activate(u: String, lessonId: String, at: Long): Int {
            focus.value = focus.value.map { if (it.lessonId == lessonId && it.learnedAt == null) it.copy(active = true, activatedAt = at) else it }; return 1
        }
        override suspend fun players(ids: List<Long>) = ids.map { GamePlayers(it, "me", "opp$it") }
        override suspend fun gameUrl(gameId: Long) = "url$gameId"
        override fun observeFocus(u: String): Flow<List<LessonFocusEntity>> = focus
        override suspend fun focusOf(u: String) = focus.value
        override suspend fun deleteFocusOf(u: String) = TODO()
        override suspend fun upsertResults(results: List<LessonResultEntity>) = TODO()
        override suspend fun deleteResultsOfGame(gameId: Long) = TODO()
        override fun observeResultsOfGame(gameId: Long): Flow<List<LessonResultEntity>> = emptyFlow()
        override fun observeResults(u: String, lessonId: String): Flow<List<LessonResultEntity>> = results.map { r -> r.filter { it.lessonId == lessonId } }
        override fun observeResultsOf(u: String): Flow<List<LessonResultEntity>> = results
        override suspend fun resultsOfGame(gameId: Long) = TODO()
        override suspend fun resultsFor(u: String, lessonId: String) = TODO()
        override suspend fun gamesToEvaluate(version: Int, before: Long, perSide: Int, afterTime: Long, afterId: Long, limit: Int): List<GameEntity> = TODO()
    }

    private fun res(game: Long, id: LessonId, ok: Boolean, applicable: Boolean = true) =
        LessonResultEntity(game, id.name, true, applicable, ok, "5|0|note", "msg", 1, game * 100)

    private var clock = 500L
    private fun vm(dao: FakeDao, activated: () -> Unit = {}) = LearnViewModel(dao, MutableStateFlow("me"), now = { clock }, onFocusActivated = activated, compute = dispatcher)

    @Test fun focusCapIsThree() = runTest(dispatcher) {
        val dao = FakeDao(); var activated = 0
        val v = vm(dao) { activated++ }
        val job = launch { v.state.collect {} }
        listOf(LessonId.DEVELOP_CASTLE, LessonId.NO_HANGING, LessonId.CLOCK_RESERVE, LessonId.TRADES).forEach { v.setFocus(it, true); advanceUntilIdle() }
        assertEquals(3, dao.focus.value.count { it.active })
        assertEquals(3, activated)
        assertTrue(v.state.value!!.full)
        assertNotNull(v.message.value)
        assertEquals(3, v.state.value!!.focus.size)
        job.cancel()
    }

    @Test fun quickTogglesNeverExceedCap() = runTest(dispatcher) {
        val dao = FakeDao(); val v = vm(dao)
        LessonId.entries.take(6).forEach { v.setFocus(it, true) } // no idle between calls
        advanceUntilIdle()
        assertEquals(3, dao.focus.value.count { it.active })
    }

    @Test fun toggleOffAndOnKeepsRowAndFreesSlot() = runTest(dispatcher) {
        val dao = FakeDao()
        val v = vm(dao)
        v.setFocus(LessonId.NO_HANGING, true); advanceUntilIdle()
        v.setFocus(LessonId.NO_HANGING, false); advanceUntilIdle()
        assertEquals(1, dao.focus.value.size); assertEquals(false, dao.focus.value[0].active)
        v.setFocus(LessonId.NO_HANGING, true); advanceUntilIdle()
        clock = 900
        v.setFocus(LessonId.NO_HANGING, false); advanceUntilIdle(); v.setFocus(LessonId.NO_HANGING, true); advanceUntilIdle()
        assertEquals(true, dao.focus.value[0].active); assertEquals(900L, dao.focus.value[0].activatedAt)
        assertNull(v.message.value)
    }

    @Test fun learnedLessonCannotBeRefocusedAndKeepsLearnedAt() = runTest(dispatcher) {
        val dao = FakeDao(); dao.focus.value = listOf(LessonFocusEntity("me", LessonId.NO_HANGING.name, 1, false, 99))
        val v = vm(dao)
        v.setFocus(LessonId.NO_HANGING, true); advanceUntilIdle()
        assertEquals(99L, dao.focus.value[0].learnedAt); assertEquals(false, dao.focus.value[0].active)
    }

    @Test fun suggestionsAndResultsListing() = runTest(dispatcher) {
        val dao = FakeDao()
        dao.results.value = (1L..4L).map { res(it, LessonId.NO_HANGING, ok = it > 2) } + res(5, LessonId.TRADES, false, applicable = false)
        val v = vm(dao)
        val job = launch { v.state.collect {} }
        advanceUntilIdle()
        val s = v.state.value!!
        assertEquals(listOf(LessonId.NO_HANGING), s.suggestions.map { it.first.lesson.id })
        assertEquals(listOf(4L, 3L, 2L, 1L), s.row(LessonId.NO_HANGING).results.map { it.gameId })
        assertTrue(s.row(LessonId.TRADES).results.isEmpty())
        assertEquals(LessonStatus.NONE, s.row(LessonId.NO_HANGING).status)
        assertEquals("url7", v.gameUrl(7))
        job.cancel()
        v.setFocus(LessonId.NO_HANGING, true); advanceUntilIdle()
        // focused lessons leave the suggestions
        val job2 = launch { v.state.collect {} }; advanceUntilIdle()
        assertTrue(v.state.value!!.suggestions.isEmpty())
        assertEquals(LessonStatus.FOCUS, v.state.value!!.row(LessonId.NO_HANGING).status)
        job2.cancel()
    }
}
