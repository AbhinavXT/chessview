package com.abhinavxt.chessview.data.learn

import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.LessonFocusEntity
import com.abhinavxt.chessview.data.insights.Outcome

const val AUTO_ANALYSE_CAP = 5

/** New games to analyse by themselves: none when the switch is off or no focus lesson is active; only games after the earliest activation. */
suspend fun gamesToAutoAnalyse(
    enabled: Boolean,
    focus: List<LessonFocusEntity>,
    unanalysedSince: suspend (since: Long, limit: Int) -> List<GameEntity>,
): List<GameEntity> {
    if (!enabled) return emptyList()
    val since = focus.filter { it.active && it.learnedAt == null }.minOfOrNull { it.activatedAt } ?: return emptyList()
    return unanalysedSince(since, AUTO_ANALYSE_CAP)
}

/** Notify only for a lesson that was active before this game and was chosen before it ended (a lesson learned on it still counts). */
fun shouldNotify(endTime: Long, focus: List<LessonFocusEntity>, verdicts: List<ActiveVerdict>) =
    verdicts.any { v -> focus.any { it.lessonId == v.lesson.name && endTime > it.activatedAt } }

/** What the notification says; null when no active lesson applied to the game. [ply] is where the review opens (first miss). */
data class FocusNote(val title: String, val text: String, val ply: Int?)

fun focusNote(opponent: String, verdicts: List<ActiveVerdict>, outcome: Outcome, learned: List<LessonId> = emptyList(), lessons: List<Lesson> = LESSONS): FocusNote? {
    val applied = verdicts.filter { it.verdict.applicable }
    if (applied.isEmpty() && learned.isEmpty()) return null
    fun name(id: LessonId) = lessons.firstOrNull { it.id == id }?.title ?: id.name
    val lines = listOfNotNull(
        applied.takeIf { it.isNotEmpty() }?.joinToString(", ") { "${name(it.lesson)} ${if (it.verdict.success) "✓" else "✗"}" },
        learned.takeIf { it.isNotEmpty() }?.joinToString(", ", "Learned: ") { name(it) },
    )
    val right = applied.count { it.verdict.success }
    val head = if (applied.isEmpty()) "vs $opponent" else "vs $opponent · $right of ${applied.size} right"
    val ply = applied.filter { !it.verdict.success }.firstNotNullOfOrNull { v -> v.verdict.evidence.firstOrNull { !it.good }?.ply }
    return FocusNote("$head (${outcome.name})", lines.joinToString("\n"), ply)
}
