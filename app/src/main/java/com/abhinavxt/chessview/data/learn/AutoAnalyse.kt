package com.abhinavxt.chessview.data.learn

import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.LessonFocusEntity

const val AUTO_ANALYSE_CAP = 5

/** New games to analyse by themselves: none when the switch is off or no focus lesson is active; only games after the earliest activation. */
suspend fun gamesToAutoAnalyse(
    enabled: Boolean,
    focus: List<LessonFocusEntity>,
    unanalysedSince: suspend (since: Long, limit: Int) -> List<GameEntity>,
): List<GameEntity> {
    if (!enabled) return emptyList()
    val since = focus.filter { it.active && it.learnedAt == null }.minOfOrNull { it.activatedAt } ?: return emptyList()
    return unanalysedSince(since, AUTO_ANALYSE_CAP).take(AUTO_ANALYSE_CAP)
}

/** What the notification says; null when no active lesson applied to the game. [ply] is where the review opens (first miss). */
data class FocusNote(val title: String, val text: String, val ply: Int?)

fun focusNote(opponent: String, verdicts: List<ActiveVerdict>, lessons: List<Lesson> = LESSONS): FocusNote? {
    val applied = verdicts.filter { it.verdict.applicable }
    if (applied.isEmpty()) return null
    val text = applied.joinToString(", ") { v -> "${lessons.firstOrNull { it.id == v.lesson }?.title ?: v.lesson.name} ${if (v.verdict.success) "✓" else "✗"}" }
    val ply = applied.filter { !it.verdict.success }.firstNotNullOfOrNull { v -> v.verdict.evidence.firstOrNull { !it.good }?.ply }
    return FocusNote("Focus check: vs $opponent", text, ply)
}
