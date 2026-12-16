package com.abhinavxt.chessview.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abhinavxt.chessview.data.database.LessonDao
import com.abhinavxt.chessview.data.database.LessonFocusEntity
import com.abhinavxt.chessview.data.database.LessonResultEntity
import com.abhinavxt.chessview.data.learn.LESSONS
import com.abhinavxt.chessview.data.learn.Lesson
import com.abhinavxt.chessview.data.learn.LessonId
import com.abhinavxt.chessview.data.learn.LessonProgress
import com.abhinavxt.chessview.data.learn.Suggestion
import com.abhinavxt.chessview.data.learn.progress
import com.abhinavxt.chessview.data.learn.suggest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

const val MAX_FOCUS = 3

enum class LessonStatus(val label: String) { FOCUS("Focus"), LEARNED("Learned"), SLIPPING("Slipping"), NONE("Not started") }

class LessonRow(
    val lesson: Lesson, val status: LessonStatus, val progress: LessonProgress,
    val focus: LessonFocusEntity?, val results: List<LessonResultEntity>, // applicable only, newest first
)

class LearnState(val rows: List<LessonRow>, val suggestions: List<Pair<LessonRow, Suggestion>>, val opponents: Map<Long, String> = emptyMap()) {
    val focus get() = rows.filter { it.status == LessonStatus.FOCUS }
    val full get() = focus.size >= MAX_FOCUS
    fun row(id: LessonId) = rows.first { it.lesson.id == id }
}

@OptIn(ExperimentalCoroutinesApi::class)
class LearnViewModel(
    private val dao: LessonDao,
    private val player: StateFlow<String>,
    private val lessons: List<Lesson> = LESSONS,
    private val now: () -> Long = { System.currentTimeMillis() / 1000 },
    /** Called after a lesson becomes a focus; a hook for the notification permission request. */
    private val onFocusActivated: () -> Unit = {},
    private val compute: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    val state: StateFlow<LearnState?> = player.flatMapLatest { u ->
        combine(dao.observeFocus(u), dao.observeResultsOf(u)) { f, r -> build(f, r) }.flowOn(compute).map { withOpponents(it) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    private fun build(focus: List<LessonFocusEntity>, results: List<LessonResultEntity>): LearnState {
        val byLesson = results.groupBy { it.lessonId }
        val rows = lessons.map { l ->
            val f = focus.firstOrNull { it.lessonId == l.id.name }
            val rs = byLesson[l.id.name].orEmpty()
            val p = progress(rs, f, l.learnAfter)
            val status = when {
                f?.active == true -> LessonStatus.FOCUS
                p.learned && p.slipping -> LessonStatus.SLIPPING
                p.learned -> LessonStatus.LEARNED
                else -> LessonStatus.NONE
            }
            LessonRow(l, status, p, f, rs.filter { it.applicable }.sortedWith(compareByDescending<LessonResultEntity> { it.endTime }.thenByDescending { it.gameId }))
        }
        val areas = lessons.associate { it.id.name to it.area }
        val suggestions = suggest(results, focus, areas).mapNotNull { s -> rows.firstOrNull { it.lesson.id.name == s.lessonId }?.let { it to s } }
        return LearnState(rows, suggestions)
    }

    // Opponent of each recent result, for the dots' spoken description.
    private suspend fun withOpponents(s: LearnState): LearnState {
        val rs = s.rows.flatMap { it.progress.recent + it.results.take(5) }.distinctBy { it.gameId }
        if (rs.isEmpty()) return s
        val byId = dao.players(rs.map { it.gameId }).associateBy { it.id }
        return LearnState(s.rows, s.suggestions, rs.mapNotNull { r -> byId[r.gameId]?.let { r.gameId to if (r.white) it.black else it.white } }.toMap())
    }

    private val focusLock = Mutex()

    fun clearMessage() { _message.value = null }

    fun setFocus(id: LessonId, on: Boolean) {
        _message.value = null
        viewModelScope.launch { focusLock.withLock {
            val u = player.value
            val rows = dao.focusOf(u)
            val cur = rows.firstOrNull { it.lessonId == id.name }
            if (!on) { dao.setActive(u, id.name, false); return@withLock }
            when {
                cur?.learnedAt != null || cur?.active == true -> return@withLock
                rows.count { it.active } >= MAX_FOCUS -> _message.value = "You can focus on $MAX_FOCUS lessons at a time. Stop one first."
                else -> {
                    // A row is only ever created here when none exists; later edits are targeted updates, so learnedAt is never overwritten.
                    if (cur == null) dao.upsertFocus(LessonFocusEntity(u.lowercase(), id.name, now(), true, null)) else dao.activate(u, id.name, now())
                    onFocusActivated()
                }
            }
        } }
    }

    suspend fun gameUrl(gameId: Long): String? = dao.gameUrl(gameId)
}
