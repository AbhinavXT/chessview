package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.data.database.AnalysisDao
import com.abhinavxt.chessview.data.database.PuzzleDao
import com.abhinavxt.chessview.data.puzzles.puzzleTags
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Relabels completed games analysed under older rules from their stored rows (no engine), retags those games'
 * puzzles and stamps [CLASSIFIER_VERSION]. One transaction per game, so a killed run resumes; running twice changes nothing.
 */
class Reclassifier(
    private val analysis: AnalysisDao,
    private val puzzles: PuzzleDao,
    private val isBook: (fen: String) -> Boolean,
    private val inTransaction: suspend (suspend () -> Unit) -> Unit = { it() },
    private val log: (String) -> Unit = {},
    private val onRelabel: suspend (gameId: Long) -> Unit = {}, // lesson results depend on the labels
) {
    private val mutex = Mutex()

    suspend fun run() = mutex.withLock {
        for (id in analysis.completedGameIdsBelow(CLASSIFIER_VERSION)) {
            try {
                inTransaction { reclassify(id) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("game $id: reclassify failed: $e")
            }
        }
    }

    private suspend fun reclassify(id: Long) {
        // The id list is stale by now: a re-analysis may have started since, so skip unless still completed and old.
        val g = analysis.gameAnalysis(id)
        if (g == null || g.completedAt == null || g.classifierVersion >= CLASSIFIER_VERSION) return
        val rows = analysis.plies(id).sortedBy { it.ply }
        // Unusable rows keep their old labels; the version is still stamped so they are not retried on every start.
        if (rows.size >= 2 && rows.indices.all { rows[it].ply == it && (rows[it].cp != null || rows[it].mate != null) }) {
            val updated = classifyGame(rows) { isBook(rows[it].fen) }.mapIndexed { i, c -> rows[i].copy(classification = c?.name) }
            if (updated != rows) { analysis.upsertPlies(updated); onRelabel(id) } // a v2 game keeps its labels: only puzzle causes get written
            val phases = summarise(updated)?.phases
            for (p in puzzles.forGame(id)) {
                val (kind, phase, cause) = puzzleTags(updated, p.ply, phases)
                val cls = updated.getOrNull(p.ply)?.classification ?: p.classification
                puzzles.updateContent(id, p.ply, p.fen, p.played, cls, p.winDrop, p.solution, p.accepted, p.pv, kind, phase, cause)
            }
        }
        analysis.setClassifierVersion(id, CLASSIFIER_VERSION)
    }
}
