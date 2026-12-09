package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.chess.replayPgn
import com.abhinavxt.chessview.data.database.AnalysisDao
import com.abhinavxt.chessview.data.database.GameAnalysisEntity
import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import com.abhinavxt.chessview.engine.EngineEval
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AnalysisRunnerTest {
    private class FakeDao : AnalysisDao {
        val plies = sortedMapOf<Int, PlyAnalysisEntity>()
        var game: GameAnalysisEntity? = null
        override fun observePlies(gameId: Long): Flow<List<PlyAnalysisEntity>> = flowOf(plies.values.toList())
        override suspend fun plies(gameId: Long) = plies.values.toList()
        override suspend fun upsertPly(ply: PlyAnalysisEntity) { plies[ply.ply] = ply }
        override suspend fun upsertPlies(plies: List<PlyAnalysisEntity>) = plies.forEach { upsertPly(it) }
        override fun observeGameAnalysis(gameId: Long): Flow<GameAnalysisEntity?> = flowOf(game)
        override suspend fun upsertGameAnalysis(analysis: GameAnalysisEntity) { game = analysis }
    }

    // Fool's mate: 4 plies, 5 positions. The mating move is deliberately not the engine's "best move".
    private val pgn = "1. f3 e5 2. g4 Qh4# 0-1"
    private val fens = replayPgn(pgn).let { p -> p.map { it.fenBefore } + p.last().fenAfter }
    private val script = listOf(
        EngineEval(0, null, "e2e4", listOf("e2e4"), 16),
        EngineEval(0, null, "e7e5", listOf("e7e5"), 16),
        EngineEval(0, null, "e2e4", listOf("e2e4"), 16),
        EngineEval(-400, null, "a7a6", listOf("a7a6"), 16),
        EngineEval(null, 0, null, emptyList(), 0),
    ).withIndex().associate { (i, e) -> fens[i] to e }

    private fun game(pgn: String = this.pgn, rules: String = "chess") = GameEntity(
        id = 1, url = "u", pgn = pgn, endTime = 0, timeClass = "", timeControl = "", rules = rules, rated = true,
        initialFen = "", finalFen = "", whiteUsername = "", whiteRating = 0, whiteResult = "", blackUsername = "",
        blackRating = 0, blackResult = "", whiteAccuracy = null, blackAccuracy = null, archiveUrl = "", importedAt = 0,
    )

    @Test fun writesOneRowPerPositionClassifiesAndCompletes() = runTest {
        val dao = FakeDao()
        val progress = mutableListOf<Int>()
        val r = AnalysisRunner(dao, {}, { script.getValue(it) }, now = { 42 }).analyse(game()) { d, t ->
            assertEquals(5, t); progress += d
        }
        assertTrue(r.isSuccess)
        assertEquals(listOf(1, 2, 3, 4, 5), progress)
        assertEquals(5, dao.plies.size)
        assertEquals("BLUNDER", dao.plies[2]!!.classification) // g4: 0 -> -400 for White
        assertEquals("GOOD", dao.plies[3]!!.classification) // Qh4# wins; not best-move match, but not a blunder
        assertNull(dao.plies[4]!!.classification)
        assertEquals(42L, dao.game!!.completedAt)
    }

    @Test fun cancelledRunResumesWithoutReanalysingSavedPlies() = runTest {
        val dao = FakeDao()
        val seen = mutableListOf<String>()
        try {
            AnalysisRunner(dao, {}, { if (seen.size == 2) throw CancellationException() else script.getValue(it).also { _ -> seen += it } })
                .analyse(game())
            fail()
        } catch (_: CancellationException) {}
        assertEquals(2, dao.plies.size)
        assertNull(dao.game!!.completedAt)

        val second = mutableListOf<String>()
        assertTrue(AnalysisRunner(dao, {}, { second += it; script.getValue(it) }).analyse(game()).isSuccess)
        assertEquals(fens.drop(2), second)
        assertNotNull(dao.game!!.completedAt)
    }

    @Test fun unreplayableGameFailsCleanly() = runTest {
        val r = AnalysisRunner(FakeDao(), {}, { error("unused") }).analyse(game(pgn = "1. Ke5 *"))
        assertTrue(r.isFailure)
        assertTrue(AnalysisRunner(FakeDao(), {}, { error("unused") }).analyse(game(rules = "chess960")).isFailure)
    }
}
