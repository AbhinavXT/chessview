package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.chess.replayOrNull
import com.abhinavxt.chessview.data.database.AnalysisDao
import com.abhinavxt.chessview.data.database.GameAnalysisEntity
import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import com.abhinavxt.chessview.engine.EngineCrashedException
import com.abhinavxt.chessview.engine.EngineEval
import com.abhinavxt.chessview.engine.SearchLimits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Analyses one game at a time; each ply is saved as it completes, so a cancelled or killed run resumes. */
class AnalysisRunner(
    private val dao: AnalysisDao,
    private val newGame: suspend () -> Unit,
    private val evaluate: suspend (fen: String, limits: SearchLimits) -> EngineEval,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()

    /** Returns failure (never throws) for an unreplayable game or a repeated engine crash; cancellation propagates. */
    suspend fun analyse(
        game: GameEntity,
        limits: SearchLimits = SearchLimits.REVIEW,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): Result<Unit> = mutex.withLock { run(game, limits, onProgress) }

    private suspend fun run(game: GameEntity, limits: SearchLimits, onProgress: (Int, Int) -> Unit): Result<Unit> {
        if (game.rules != "chess") return Result.failure(IllegalStateException("Only standard chess can be analysed"))
        val plies = withContext(Dispatchers.Default) { replayOrNull(game.pgn) }
        if (plies.isNullOrEmpty()) return Result.failure(IllegalStateException("This game's moves could not be replayed"))
        val total = plies.size + 1
        val fens = plies.map { it.fenBefore } + plies.last().fenAfter
        val whiteToMove = fens.map { f -> f.split(' ').getOrNull(1)?.let { it == "w" } }
        if (null in whiteToMove) return Result.failure(IllegalStateException("Invalid position in game"))
        return try {
            // Stored plies were searched to the previous run's depth; reuse them only if that is at least as deep.
            val existing = dao.gameAnalysis(game.id)
            val previous = existing?.depth ?: 0
            val reuse = previous >= limits.depth
            val depth = maxOf(previous, limits.depth).takeIf { reuse } ?: limits.depth // reused deep rows keep their label
            // Keep the previous depth until completion, so a killed upgrade run is not mistaken for a finished one.
            dao.upsertGameAnalysis(GameAnalysisEntity(game.id, ENGINE, existing?.depth ?: limits.depth, null))
            // A saved row is reusable only if it is for this position and holds a usable score.
            val rows = (if (reuse) dao.plies(game.id) else emptyList())
                .filter { it.ply in 0 until total && it.fen == fens[it.ply] && (it.cp != null || it.mate != null) }
                .associateBy { it.ply }.toMutableMap()
            if (rows.size < total) newGame()
            for (i in 0 until total) {
                if (i !in rows) {
                    val e = evaluateWithRetry(fens[i], limits)
                    val p = plies.getOrNull(i)
                    rows[i] = PlyAnalysisEntity(
                        game.id, i, fens[i], p?.uci, p?.san, e.cpWhite, e.mateWhite, e.bestMove,
                        e.pv.joinToString(" "), e.depth, null,
                        e.second?.cpWhite, e.second?.mateWhite, e.second?.bestMove,
                    ).also { dao.upsertPly(it) }
                }
                onProgress(i + 1, total)
            }
            val classified = withContext(Dispatchers.Default) {
                val win = (0 until total).map { i -> rows.getValue(i).let { winPercent(it.cp, it.mate, whiteToMove[i]!!) } }
                (0 until total).map { i ->
                    val r = rows.getValue(i)
                    val move = r.move ?: return@map r
                    r.copy(classification = classify(move, r.bestMove, winDrop(win[i], win[i + 1], whiteToMove[i]!!), rows.getValue(i + 1).mate == 0).name)
                }
            }
            dao.completeGame(game.id, classified, GameAnalysisEntity(game.id, ENGINE, depth, now()))
            Result.success(Unit)
        } catch (e: EngineCrashedException) {
            Result.failure(e)
        }
    }

    private suspend fun evaluateWithRetry(fen: String, limits: SearchLimits): EngineEval =
        try { evaluateChecked(fen, limits) } catch (_: EngineCrashedException) { evaluateChecked(fen, limits) }

    // No info line means no usable score; treat it like a crash so nothing unusable is saved.
    private suspend fun evaluateChecked(fen: String, limits: SearchLimits): EngineEval = evaluate(fen, limits).also {
        if (it.cpWhite == null && it.mateWhite == null) throw EngineCrashedException("engine returned no score")
    }

    companion object {
        /** Lines searched per position: line 1 is the score, line 2 feeds "only move" detection. Set to 1 to switch it off. */
        const val LINES = 2
        private const val ENGINE = "Stockfish"
    }
}
