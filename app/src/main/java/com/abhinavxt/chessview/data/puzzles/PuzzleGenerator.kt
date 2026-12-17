package com.abhinavxt.chessview.data.puzzles

import com.abhinavxt.chessview.data.analysis.PuzzleRules
import com.abhinavxt.chessview.data.analysis.summarise
import com.abhinavxt.chessview.data.database.AnalysisDao
import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.OpeningCardDao
import com.abhinavxt.chessview.data.database.PuzzleDao
import com.abhinavxt.chessview.data.database.PuzzleEntity
import com.abhinavxt.chessview.engine.EngineCrashedException
import com.abhinavxt.chessview.engine.EngineEval
import kotlinx.coroutines.CancellationException

class PuzzleGenerator(
    private val analysisDao: AnalysisDao,
    private val puzzleDao: PuzzleDao,
    private val tracked: suspend () -> Set<String>, // lowercase usernames; a game yields puzzles for each tracked player on it
    private val lines: suspend (fen: String) -> List<EngineEval>, // engine.analyseLines(fen, PuzzleRules.LINES)
    private val now: () -> Long = System::currentTimeMillis,
    private val log: (String) -> Unit = {},
    private val openingCards: OpeningCardDao? = null, // null = no opening cards (tests)
) {
    /** Idempotent. Throws on a repeated engine crash; nothing is written until every candidate is done. */
    suspend fun generate(game: GameEntity) {
        val plies = analysisDao.plies(game.id)
        if (plies.isEmpty() || plies.any { it.move != null && it.classification == null }) return // analysis not complete
        val on = setOf(game.whiteUsername.lowercase(), game.blackUsername.lowercase())
        val candidates = tracked().filter { it.lowercase() in on }.flatMap { puzzleCandidates(game, plies, it) }.sortedBy { it.ply }
        val phases = summarise(plies)?.phases
        val existing = puzzleDao.forGame(game.id).associateBy { it.ply }
        val fresh = candidates.mapNotNull { c ->
            val old = existing[c.ply]?.takeIf { it.fen == c.fen && it.accepted.isNotEmpty() }
            val (solution, accepted, pv) = if (old != null) {
                Triple(old.solution, old.accepted, old.pv)
            } else {
                val ls = linesRetry(c.fen)
                val best = ls.firstOrNull()?.bestMove
                // Line 1 equal to the played move means the review "mistake" was a shallow-depth artefact.
                if (best == null || best == c.played) return@mapNotNull null
                val acc = acceptedMoves(c.fen, ls).filter { it != c.played }
                if (acc.size > PuzzleRules.MAX_ACCEPTED) return@mapNotNull null
                Triple(best, (listOf(best) + acc).distinct().joinToString(" "), ls.first().pv.joinToString(" "))
            }
            val (kind, phase, cause) = puzzleTags(plies, c.ply, phases)
            PuzzleEntity(game.id, c.ply, c.fen, c.played, c.classification, c.winDrop, solution, accepted, pv, now(), kind = kind, phase = phase, cause = cause)
        }
        log("game ${game.id}: ${candidates.size} candidates, ${fresh.size} kept")
        puzzleDao.replaceForGame(game.id, fresh)
        openingCards?.let { dao ->
            // insertNew then updateContent: a repeat run refreshes the content but never resets box or dueAt.
            for (me in tracked().filter { it.lowercase() in on }) {
                val c = openingCard(game, plies, me, phases, now()) ?: continue
                dao.insertNew(listOf(c))
                dao.updateContent(c.username, c.fen, c.path, c.played, c.accepted, c.classification, c.gameId, c.ply, game.endTime)
            }
        }
    }

    /** Every game with a completed analysis; a failing game is logged and skipped. */
    suspend fun backfill(games: List<GameEntity>) {
        val done = analysisDao.completedGameIds().toSet()
        for (g in games) {
            if (g.id !in done) continue
            try {
                generate(g)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("game ${g.id}: backfill failed: $e")
            }
        }
    }

    private suspend fun linesRetry(fen: String) = try { lines(fen) } catch (_: EngineCrashedException) { lines(fen) }
}
