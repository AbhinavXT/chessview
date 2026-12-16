package com.abhinavxt.chessview.data.learn

import com.abhinavxt.chessview.data.database.LessonDao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Evaluates analysed games that have no lesson results at [LESSONS_VERSION], oldest first, in small batches. No engine,
 * no notifications, never touches focus rows beyond what the evaluator does. Each game is its own transaction, so a
 * killed run resumes where it stopped; a failing game is logged and skipped.
 */
class LessonBackfill(
    private val dao: LessonDao,
    private val evaluator: LessonEvaluator,
    private val log: (String) -> Unit = {},
    private val batch: Int = 20,
    private val perSide: Int = CHECKS.size,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()

    suspend fun run() = mutex.withLock {
        val start = now() // games analysed from now on are the post-analysis hook's
        var time = Long.MIN_VALUE
        var id = Long.MIN_VALUE
        while (true) {
            val games = dao.gamesToEvaluate(LESSONS_VERSION, start, perSide, time, id, batch)
            if (games.isEmpty()) return
            for (g in games) {
                try { evaluator.evaluate(g) } catch (e: CancellationException) { throw e } catch (e: Exception) { log("game ${g.id}: lessons failed: $e") }
            }
            time = games.last().endTime
            id = games.last().id
        }
    }
}
