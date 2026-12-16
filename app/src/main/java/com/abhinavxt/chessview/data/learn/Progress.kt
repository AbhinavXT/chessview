package com.abhinavxt.chessview.data.learn

import com.abhinavxt.chessview.data.database.LessonFocusEntity
import com.abhinavxt.chessview.data.database.LessonResultEntity

const val RECENT_RESULTS = 10
const val BASELINE_RESULTS = 20
const val SUGGEST_WINDOW = 30
const val SUGGEST_MIN_APPLICABLE = 3
const val SUGGEST_MAX = 3
const val SLIPPING_WINDOW = 5
const val SLIPPING_WRONG = 2
const val TACTICS_WEIGHT = 1.5

data class LessonProgress(
    val recent: List<LessonResultEntity>, // applicable, newest first, max 10
    val streak: Int, // consecutive successes since activation, newest first
    val sinceRight: Int, val sinceTotal: Int, // applicable games that ended after activation
    val beforeRight: Int, val beforeTotal: Int, // last 20 applicable before activation (baseline)
    val learned: Boolean, val slipping: Boolean,
)

data class Suggestion(val lessonId: String, val reason: String, val score: Double)

/** [results] are one lesson's, for one player, in any order. A null [focus] means nothing counts as "since". */
fun progress(results: List<LessonResultEntity>, focus: LessonFocusEntity?, learnAfter: Int): LessonProgress {
    val applicable = results.filter { it.applicable }.sortedWith(compareByDescending<LessonResultEntity> { it.endTime }.thenByDescending { it.gameId })
    val at = focus?.activatedAt ?: Long.MAX_VALUE
    val since = applicable.filter { it.endTime > at }
    val before = applicable.filter { it.endTime <= at }.take(BASELINE_RESULTS)
    val streak = since.takeWhile { it.success }.size
    val learned = focus?.learnedAt != null || streak >= learnAfter // sticky: the evaluator sets learnedAt the first time the streak is reached
    val slipping = learned && applicable.take(SLIPPING_WINDOW).count { !it.success } >= SLIPPING_WRONG
    return LessonProgress(applicable.take(RECENT_RESULTS), streak, since.count { it.success }, since.size, before.count { it.success }, before.size, learned, slipping)
}

/** Lessons to work on next: most wrong in the last 30 games, weighted by area. [areas] maps lesson id to its area. */
fun suggest(results: List<LessonResultEntity>, focus: List<LessonFocusEntity>, areas: Map<String, Area>): List<Suggestion> {
    val window = results.groupBy { it.gameId }.entries.sortedWith(compareByDescending<Map.Entry<Long, List<LessonResultEntity>>> { e -> e.value.maxOf { it.endTime } }.thenByDescending { it.key })
        .take(SUGGEST_WINDOW)
    val inWindow = window.flatMap { it.value }.filter { it.applicable }.groupBy { it.lessonId }
    val active = focus.filter { it.active }.map { it.lessonId }.toSet()
    val learned = focus.filter { it.learnedAt != null }.map { it.lessonId }.toSet()
    return inWindow.mapNotNull { (id, rs) ->
        val area = areas[id] ?: return@mapNotNull null
        val wrong = rs.count { !it.success }
        if (id in active || id in learned || wrong == 0 || rs.size < SUGGEST_MIN_APPLICABLE) return@mapNotNull null
        Suggestion(id, "Wrong in $wrong of your last ${window.size} games.", wrong * if (area == Area.TACTICS) TACTICS_WEIGHT else 1.0)
    }.sortedByDescending { it.score }.take(SUGGEST_MAX)
}
