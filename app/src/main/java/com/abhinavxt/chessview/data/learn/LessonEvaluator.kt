package com.abhinavxt.chessview.data.learn

import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.LessonDao
import com.abhinavxt.chessview.data.database.LessonResultEntity
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import com.abhinavxt.chessview.data.insights.endReasonOf
import com.abhinavxt.chessview.data.insights.outcomeOf
import kotlinx.coroutines.CancellationException

/** A verdict on a lesson the player has in focus; [username] is lowercase. */
data class ActiveVerdict(val username: String, val lesson: LessonId, val verdict: Verdict)

/** [firstTime]: the game had no results before this run. */
data class EvalOutcome(val firstTime: Boolean, val verdicts: List<ActiveVerdict>, val newlyLearned: List<LessonId>)

/**
 * Checks every lesson on one analysed game, for each tracked player on it, from the stored rows alone (no engine),
 * stores the results and marks focus lessons whose streak has reached `learnAfter` as learned. Idempotent.
 */
class LessonEvaluator(
    private val dao: LessonDao,
    private val plies: suspend (gameId: Long) -> List<PlyAnalysisEntity>,
    private val tracked: suspend () -> Set<String>, // lowercase usernames
    private val inTransaction: suspend (suspend () -> Unit) -> Unit = { it() },
    private val now: () -> Long = { System.currentTimeMillis() / 1000 },
    private val log: (String) -> Unit = {},
    private val checks: Map<LessonId, LessonCheck> = CHECKS,
    private val lessons: List<Lesson> = LESSONS,
) {
    suspend fun evaluate(game: GameEntity): EvalOutcome {
        val rows = plies(game.id)
        val on = tracked().filter { it in setOf(game.whiteUsername.lowercase(), game.blackUsername.lowercase()) }
        val firstTime = dao.resultsOfGame(game.id).isEmpty()
        val results = mutableListOf<LessonResultEntity>()
        val verdicts = mutableMapOf<Pair<String, LessonId>, Verdict>()
        for (white in listOf(true, false)) {
            val me = (if (white) game.whiteUsername else game.blackUsername).lowercase()
            if (me !in on) continue
            val input = try {
                val mine = if (white) game.whiteResult else game.blackResult
                LessonInput.from(game, rows, white, outcomeOf(mine), endReasonOf(game.whiteResult, game.blackResult))
            } catch (e: CancellationException) { throw e } catch (e: Exception) { log("game ${game.id}: input failed: $e"); null } ?: continue
            for ((id, check) in checks) {
                val v = try { check.check(input) } catch (e: CancellationException) { throw e } catch (e: Exception) {
                    log("game ${game.id}: $id failed: $e"); continue
                }
                results += LessonResultEntity(game.id, id.name, white, v.applicable, v.success, encodeEvidence(v.evidence), v.message, LESSONS_VERSION, game.endTime)
                verdicts[me to id] = v
            }
        }
        val learned = mutableListOf<Pair<String, LessonId>>()
        val active = mutableSetOf<Pair<String, String>>() // focus lessons active before this game, so a lesson learned now is still reported
        inTransaction {
            dao.upsertResults(results)
            for (me in on) for (f in dao.focusOf(me)) {
                if (!f.active || f.learnedAt != null) continue
                active += me to f.lessonId
                val id = LessonId.entries.firstOrNull { it.name == f.lessonId } ?: continue
                val lesson = lessons.firstOrNull { it.id == id } ?: continue
                if (progress(dao.resultsFor(me, f.lessonId), f, lesson.learnAfter).learned && dao.markLearned(me, f.lessonId, now()) > 0) learned += me to id
            }
        }
        return EvalOutcome(
            firstTime,
            verdicts.filter { (k, _) -> (k.first to k.second.name) in active }.map { (k, v) -> ActiveVerdict(k.first, k.second, v) },
            learned.map { it.second },
        )
    }

    /** The post-analysis hook: a failure is logged, never thrown (the backfill retries). */
    suspend fun afterAnalysis(game: GameEntity): EvalOutcome? =
        try { evaluate(game) } catch (e: CancellationException) { throw e } catch (e: Exception) { log("game ${game.id}: evaluation failed: $e"); null }
}
