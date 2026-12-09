package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.chess.replayOrNull
import com.abhinavxt.chessview.data.database.AnalysisDao
import com.abhinavxt.chessview.data.database.GameAnalysisEntity
import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import com.abhinavxt.chessview.engine.EngineCrashedException
import com.abhinavxt.chessview.engine.EngineEval
import com.abhinavxt.chessview.engine.SearchLimits

/** Analyses one game at a time; each ply is saved as it completes, so a cancelled or killed run resumes. */
class AnalysisRunner(
    private val dao: AnalysisDao,
    private val newGame: suspend () -> Unit,
    private val evaluate: suspend (fen: String) -> EngineEval,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** Returns failure (never throws) for an unreplayable game or a repeated engine crash; cancellation propagates. */
    suspend fun analyse(game: GameEntity, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): Result<Unit> {
        if (game.rules != "chess") return Result.failure(IllegalStateException("Only standard chess can be analysed"))
        val plies = replayOrNull(game.pgn)
            ?: return Result.failure(IllegalStateException("This game's moves could not be replayed"))
        val total = plies.size + 1
        val fens = plies.map { it.fenBefore } + (plies.lastOrNull()?.fenAfter ?: game.initialFen)
        val whiteToMove = fens.map { it.split(' ')[1] == "w" }
        return try {
            dao.upsertGameAnalysis(GameAnalysisEntity(game.id, ENGINE, SearchLimits.REVIEW.depth, null))
            val rows = dao.plies(game.id).associateBy { it.ply }.toMutableMap()
            newGame()
            for (i in 0 until total) {
                if (i !in rows) {
                    val e = evaluateWithRetry(fens[i])
                    val p = plies.getOrNull(i)
                    rows[i] = PlyAnalysisEntity(
                        game.id, i, fens[i], p?.uci, p?.san, e.cpWhite, e.mateWhite, e.bestMove,
                        e.pv.joinToString(" "), e.depth, null,
                    ).also { dao.upsertPly(it) }
                }
                onProgress(i + 1, total)
            }
            val win = (0 until total).map { i -> rows.getValue(i).let { winPercent(it.cp, it.mate, whiteToMove[i]) } }
            val classified = (0 until total).map { i ->
                val r = rows.getValue(i)
                val move = r.move ?: return@map r
                r.copy(classification = classify(move, r.bestMove, winDrop(win[i], win[i + 1], whiteToMove[i])).name)
            }
            dao.completeGame(game.id, classified, GameAnalysisEntity(game.id, ENGINE, SearchLimits.REVIEW.depth, now()))
            Result.success(Unit)
        } catch (e: EngineCrashedException) {
            Result.failure(e)
        }
    }

    private suspend fun evaluateWithRetry(fen: String): EngineEval =
        try { evaluate(fen) } catch (_: EngineCrashedException) { evaluate(fen) }

    private companion object {
        const val ENGINE = "Stockfish"
    }
}
