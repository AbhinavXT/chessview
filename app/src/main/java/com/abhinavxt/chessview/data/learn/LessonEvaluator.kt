package com.abhinavxt.chessview.data.learn

import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.LessonDao
import com.abhinavxt.chessview.data.database.LessonResultEntity
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import com.abhinavxt.chessview.data.insights.endReasonOf
import com.abhinavxt.chessview.data.insights.outcomeOf
import com.abhinavxt.chessview.data.database.ExplorerRow
import com.abhinavxt.chessview.data.insights.OpeningTree
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
    /** (username, white, afterTime, afterId, beforeTime, beforeId, limit): games strictly between the cursors, oldest first. */
    private val earlierGames: suspend (String, Boolean, Long, Long, Long, Long, Int) -> List<ExplorerRow> = { _, _, _, _, _, _, _ -> emptyList() },
) {
    private class Repertoire(val tree: OpeningTree = OpeningTree(), var time: Long = Long.MIN_VALUE, var id: Long = Long.MIN_VALUE)

    // shortcut: a game imported later with an endTime before the cursor is missed until restart; rebuild on a signature change if it matters.
    private val repertoires = HashMap<Pair<String, Boolean>, Repertoire>()
    private val repertoireLock = Mutex() // the trees are mutable and the hook and the backfill may evaluate at once

    /**
     * My games of this colour that ended before [game]. The cached tree only grows forward (the backfill, oldest first); a game at or
     * before its cursor gets a throwaway tree instead, so newest-first and oldest-first callers cannot thrash the cache.
     */
    private suspend fun repertoireBefore(me: String, white: Boolean, game: GameEntity): OpeningTree {
        val cached = repertoires[me to white]
        val behind = cached != null && (cached.time > game.endTime || (cached.time == game.endTime && cached.id >= game.id))
        val r = if (behind) Repertoire() else cached ?: Repertoire().also { repertoires[me to white] = it }
        while (true) {
            val page = earlierGames(me, white, r.time, r.id, game.endTime, game.id, 200)
            if (page.isEmpty()) return r.tree
            for (g in page) {
                // a game that cannot be read is skipped; the cursor moves on either way, so nothing is counted twice
                try { r.tree.addPgn(g.id, g.endTime, outcomeOf(g.result), g.pgn) } catch (e: CancellationException) { throw e } catch (e: Exception) { log("game ${g.id}: repertoire skipped: $e") }
                r.time = g.endTime; r.id = g.id
            }
        }
    }

    suspend fun evaluate(game: GameEntity): EvalOutcome {
        val rows = plies(game.id)
        val on = tracked().filter { it in setOf(game.whiteUsername.lowercase(), game.blackUsername.lowercase()) }
        val firstTime = dao.resultsOfGame(game.id).isEmpty()
        val results = mutableListOf<LessonResultEntity>()
        val verdicts = mutableMapOf<Pair<String, LessonId>, Verdict>()
        for (white in listOf(true, false)) {
            val me = (if (white) game.whiteUsername else game.blackUsername).lowercase()
            if (me !in on) continue
            repertoireLock.withLock {
                var repertoireFailed = false
                val input = try {
                    val mine = if (white) game.whiteResult else game.blackResult
                    val tree = try { repertoireBefore(me, white, game) } catch (e: CancellationException) { throw e } catch (e: Exception) { log("game ${game.id}: repertoire failed: $e"); repertoireFailed = true; null }
                    LessonInput.from(game, rows, white, outcomeOf(mine), endReasonOf(game.whiteResult, game.blackResult), tree)
                } catch (e: CancellationException) { throw e } catch (e: Exception) { log("game ${game.id}: input failed: $e"); null }
                for ((id, check) in checks) {
                    if (input == null) break
                    if (repertoireFailed && id == LessonId.REPERTOIRE) continue // no result stored, so the backfill retries it
                    val v = try { check.check(input) } catch (e: CancellationException) { throw e } catch (e: Exception) {
                        log("game ${game.id}: $id failed: $e"); continue
                    }
                    results += LessonResultEntity(game.id, id.name, white, v.applicable, v.success, encodeEvidence(v.evidence), v.message, LESSONS_VERSION, game.endTime)
                    verdicts[me to id] = v
                }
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
