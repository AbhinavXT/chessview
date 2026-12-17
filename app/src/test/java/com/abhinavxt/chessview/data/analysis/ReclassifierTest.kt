package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.data.analysis.ClassifyGameTest.Ev
import com.abhinavxt.chessview.data.database.AnalysisDao
import com.abhinavxt.chessview.data.database.GameAnalysisEntity
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import com.abhinavxt.chessview.data.database.PuzzleDao
import com.abhinavxt.chessview.data.database.PuzzleEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import com.abhinavxt.chessview.data.puzzles.puzzleTags
import org.junit.Assert.assertNotNull
import org.junit.Test

class ReclassifierTest {
    private class Analysis(var rows: List<PlyAnalysisEntity>, var game: GameAnalysisEntity) : AnalysisDao {
        var writes = 0
        override fun observePlies(gameId: Long): Flow<List<PlyAnalysisEntity>> = flowOf(rows)
        override suspend fun plies(gameId: Long) = rows
        override suspend fun upsertPly(ply: PlyAnalysisEntity) = TODO()
        override suspend fun upsertPlies(plies: List<PlyAnalysisEntity>) { writes++; rows = plies }
        override fun observeGameAnalysis(gameId: Long): Flow<GameAnalysisEntity?> = flowOf(game)
        override suspend fun gameAnalysis(gameId: Long) = game
        override suspend fun completedGameIds() = listOf(game.gameId)
        override suspend fun completedGameIdsBelow(version: Int) = listOf(game.gameId).filter { game.classifierVersion < version }
        override suspend fun setClassifierVersion(gameId: Long, version: Int) { game = game.copy(classifierVersion = version) }
        override suspend fun upsertGameAnalysis(analysis: GameAnalysisEntity) = TODO()
    }

    private class Puzzles(var rows: List<PuzzleEntity>) : PuzzleDao {
        override suspend fun due(now: Long, limit: Int, username: String) = TODO()
        override suspend fun mine(username: String): List<PuzzleEntity> = TODO()
        override suspend fun dueReviews(now: Long, limit: Int, username: String): List<PuzzleEntity> = TODO()
        override fun observeDueReviewCount(now: Long, username: String): kotlinx.coroutines.flow.Flow<Int> = TODO()
        override suspend fun forGame(gameId: Long) = rows
        override fun observeStats(now: Long, username: String) = TODO()
        override suspend fun recordResult(gameId: Long, ply: Int, failed: Int, result: String, now: Long, box: Int, dueAt: Long) = TODO()
        override suspend fun insertNew(puzzles: List<PuzzleEntity>) = TODO()
        override suspend fun updateContent(
            gameId: Long, ply: Int, fen: String, played: String, classification: String,
            winDrop: Double, solution: String, accepted: String, pv: String, kind: String?, phase: String?, cause: String?,
        ) { rows = rows.map { if (it.ply == ply) it.copy(classification = classification, kind = kind, phase = phase, cause = cause) else it } }
        override suspend fun setReason(gameId: Long, ply: Int, reason: String?) = TODO()
        override suspend fun deleteStaleUnattempted(gameId: Long, keep: List<Int>) = TODO()
        override suspend fun replaceForGame(gameId: Long, fresh: List<PuzzleEntity>) = TODO()
    }

    private val t = ClassifyGameTest()
    private val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
    // White's second move (ply 2) loses 300 cp: a blunder, stored as a v1 "MISTAKE".
    private val old = t.rows(start, listOf("e2e4", "e7e5", "g1f3", "b8c6"),
        listOf(Ev(0, "a2a3"), Ev(0, "e7e5"), Ev(0, "d2d4"), Ev(-300, "a7a6"), Ev(-300, "a7a6")))
        .map { it.copy(classification = if (it.move == null) null else "GOOD") }

    @Test fun relabelsRetagsAndIsIdempotent() = runTest {
        val puzzle = PuzzleEntity(1, 2, old[2].fen, "g1f3", "MISTAKE", 20.0, "d2d4", "d2d4", "d2d4", 5, attempts = 3, failures = 1,
            lastResult = "FAILED", lastAttemptAt = 9, box = 2, dueAt = 77, myReason = "SHORT_OF_TIME")
        val analysis = Analysis(old, GameAnalysisEntity(1, "Stockfish", 12, 5, 1))
        val puzzles = Puzzles(listOf(puzzle))
        val r = Reclassifier(analysis, puzzles, { false })

        r.run()
        assertEquals(CLASSIFIER_VERSION, analysis.game.classifierVersion)
        assertEquals("BLUNDER", analysis.rows[2].classification)
        val p = puzzles.rows.single()
        assertEquals("BLUNDER", p.classification)
        assertEquals("OPENING", p.phase)
        assertEquals(puzzleTags(analysis.rows, 2, null).third, p.cause)
        assertNotNull(p.cause) // backfilled
        assertEquals("SHORT_OF_TIME", p.myReason) // user input survives
        assertEquals(listOf(3, 1, "FAILED", 9L, 2, 77L), listOf(p.attempts, p.failures, p.lastResult, p.lastAttemptAt, p.box, p.dueAt))

        val snapshot = Triple(analysis.rows, puzzles.rows, analysis.writes)
        r.run() // already current: nothing to do
        assertEquals(snapshot, Triple(analysis.rows, puzzles.rows, analysis.writes))
        analysis.game = analysis.game.copy(classifierVersion = 1)
        r.run() // forced rerun gives the same labels
        assertEquals(snapshot.first, analysis.rows)
        assertEquals(snapshot.second, puzzles.rows)
    }

    @Test fun relabelNotifiesOnlyWhenLabelsChange() = runTest {
        val relabelled = mutableListOf<Long>()
        val stale = Analysis(old, GameAnalysisEntity(1, "Stockfish", 12, 5, 1))
        Reclassifier(stale, Puzzles(emptyList()), { false }, onRelabel = { relabelled += it }).run()
        assertEquals(listOf(1L), relabelled)
        val current = Analysis(stale.rows, GameAnalysisEntity(1, "Stockfish", 12, 5, 1))
        Reclassifier(current, Puzzles(emptyList()), { false }, onRelabel = { relabelled += it }).run()
        assertEquals(listOf(1L), relabelled) // same labels again: nothing to clear
    }

    @Test fun currentLabelsAreNotRewrittenOnlyCausesAre() = runTest {
        val current = old.mapIndexed { i, r -> r.copy(classification = classifyGame(old) { false }[i]?.name) }
        val noPuzzles = Analysis(current, GameAnalysisEntity(1, "Stockfish", 12, 5, 2))
        Reclassifier(noPuzzles, Puzzles(emptyList()), { false }).run()
        assertEquals(0, noPuzzles.writes)
        assertEquals(CLASSIFIER_VERSION, noPuzzles.game.classifierVersion)

        val withPuzzle = Analysis(current, GameAnalysisEntity(1, "Stockfish", 12, 5, 2))
        val puzzles = Puzzles(listOf(PuzzleEntity(1, 2, current[2].fen, "g1f3", "BLUNDER", 20.0, "d2d4", "d2d4", "d2d4", 5)))
        Reclassifier(withPuzzle, puzzles, { false }).run()
        assertEquals(0, withPuzzle.writes)
        assertNotNull(puzzles.rows.single().cause)
    }

    @Test fun badRowDoesNotFailTheTags() {
        val bad = old.mapIndexed { i, r -> if (i == 2) r.copy(fen = "garbage") else r }
        puzzleTags(bad, 2, null) // must not throw
    }

    @Test fun skipsAGameThatIsBeingReanalysed() = runTest {
        val analysis = Analysis(old, GameAnalysisEntity(1, "Stockfish", 12, null, 1)) // completedAt cleared by a new run
        val ids = object : AnalysisDao by analysis { override suspend fun completedGameIdsBelow(version: Int) = listOf(1L) }
        Reclassifier(ids, Puzzles(emptyList()), { false }).run()
        assertEquals(0, analysis.writes)
        assertEquals(1, analysis.game.classifierVersion)
    }

    @Test fun bookComesFromTheStoredPositions() = runTest {
        val analysis = Analysis(old, GameAnalysisEntity(1, "Stockfish", 12, 5, 1))
        val book = old.take(3).map { it.fen }.toSet() + old[3].fen // positions 0..3; the move into position 1 is book
        Reclassifier(analysis, Puzzles(emptyList()), { it in book }).run()
        assertEquals("BOOK", analysis.rows[0].classification)
    }
}
