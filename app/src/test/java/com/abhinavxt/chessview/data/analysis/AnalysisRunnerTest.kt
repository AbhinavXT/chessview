package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.chess.replayPgn
import com.abhinavxt.chessview.data.database.AnalysisDao
import com.abhinavxt.chessview.data.database.GameAnalysisEntity
import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import com.abhinavxt.chessview.engine.EngineCrashedException
import com.abhinavxt.chessview.engine.EngineEval
import com.abhinavxt.chessview.engine.SearchLimits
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
        override suspend fun completedGameIds() = listOfNotNull(game?.takeIf { it.completedAt != null }?.gameId)
        override suspend fun upsertPly(ply: PlyAnalysisEntity) { plies[ply.ply] = ply }
        override suspend fun upsertPlies(plies: List<PlyAnalysisEntity>) = plies.forEach { upsertPly(it) }
        override fun observeGameAnalysis(gameId: Long): Flow<GameAnalysisEntity?> = flowOf(game)
        override suspend fun gameAnalysis(gameId: Long) = game
        override suspend fun completedGameIdsBelow(version: Int) = listOfNotNull(game?.takeIf { it.completedAt != null && it.classifierVersion < version }?.gameId)
        override suspend fun setClassifierVersion(gameId: Long, version: Int) { game = game?.copy(classifierVersion = version) }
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
        val r = AnalysisRunner(dao, {}, { f, _ -> script.getValue(f) }, now = { 42 }).analyse(game(), onProgress = { d, t ->
            assertEquals(5, t); progress += d
        })
        assertTrue(r.isSuccess)
        assertEquals(listOf(1, 2, 3, 4, 5), progress)
        assertEquals(5, dao.plies.size)
        assertEquals("BLUNDER", dao.plies[2]!!.classification) // g4: 0 -> -400 for White
        assertEquals("BEST", dao.plies[3]!!.classification) // Qh4# is not the engine's "best move" but a mating move is always best
        assertNull(dao.plies[4]!!.classification)
        assertEquals(42L, dao.game!!.completedAt)
    }

    @Test fun storesSecondLineScoreAndMove() = runTest {
        val dao = FakeDao()
        val second = EngineEval(-50, null, "d2d4", listOf("d2d4"), 16)
        val mate2 = EngineEval(null, 3, "g1f3", listOf("g1f3"), 16)
        val s = script + (fens[0] to script.getValue(fens[0]).copy(second = second)) + (fens[1] to script.getValue(fens[1]).copy(second = mate2))
        assertTrue(AnalysisRunner(dao, {}, { f, _ -> s.getValue(f) }).analyse(game()).isSuccess)
        assertEquals(Triple(-50, null, "d2d4"), dao.plies[0]!!.let { Triple(it.cp2, it.mate2, it.secondMove) })
        assertEquals(Triple(null, 3, "g1f3"), dao.plies[1]!!.let { Triple(it.cp2, it.mate2, it.secondMove) })
        assertNull(dao.plies[2]!!.secondMove) // no second line reported
        assertEquals(CLASSIFIER_VERSION, dao.game!!.classifierVersion)
    }

    @Test fun cancelledRunResumesWithoutReanalysingSavedPlies() = runTest {
        val dao = FakeDao()
        val seen = mutableListOf<String>()
        try {
            AnalysisRunner(dao, {}, { f, _ -> if (seen.size == 2) throw CancellationException() else script.getValue(f).also { _ -> seen += f } })
                .analyse(game())
            fail()
        } catch (_: CancellationException) {}
        assertEquals(2, dao.plies.size)
        assertNull(dao.game!!.completedAt)

        val second = mutableListOf<String>()
        assertTrue(AnalysisRunner(dao, {}, { f, _ -> second += f; script.getValue(f) }).analyse(game()).isSuccess)
        assertEquals(fens.drop(2), second)
        assertNotNull(dao.game!!.completedAt)
    }

    @Test fun retrySucceedsAfterOneCrashButTwoFail() = runTest {
        var crashes = 1
        val ok = AnalysisRunner(FakeDao(), {}, { f, _ -> if (crashes-- > 0) throw EngineCrashedException("x") else script.getValue(f) })
        assertTrue(ok.analyse(game()).isSuccess)
        val bad = AnalysisRunner(FakeDao(), {}, { f, _ -> throw EngineCrashedException("x") }).analyse(game())
        assertTrue(bad.exceptionOrNull() is EngineCrashedException)
    }

    @Test fun cancellationPropagates() = runTest {
        try { AnalysisRunner(FakeDao(), {}, { f, _ -> throw CancellationException() }).analyse(game()); fail() } catch (_: CancellationException) {}
    }

    @Test fun rerunOfCompletedGameMakesNoEngineCalls() = runTest {
        val dao = FakeDao()
        AnalysisRunner(dao, {}, { f, _ -> script.getValue(f) }).analyse(game())
        val before = dao.plies.values.map { it.classification }
        var calls = 0
        assertTrue(AnalysisRunner(dao, { calls++ }, { f, _ -> calls++; script.getValue(f) }).analyse(game()).isSuccess)
        assertEquals(0, calls)
        assertEquals(before, dao.plies.values.map { it.classification })
    }

    @Test fun firstPlyIsBestWhenItMatchesEngine() = runTest {
        val dao = FakeDao()
        val s = script + (fens[0] to script.getValue(fens[0]).copy(bestMove = "f2f3"))
        AnalysisRunner(dao, {}, { f, _ -> s.getValue(f) }).analyse(game())
        assertEquals("BEST", dao.plies[0]!!.classification)
    }

    @Test fun nullScoreIsNeverSavedAndRowsWithoutScoreAreRedone() = runTest {
        val dao = FakeDao()
        val noScore = EngineEval(null, null, null, emptyList(), 0)
        assertTrue(AnalysisRunner(dao, {}, { f, _ -> noScore }).analyse(game()).isFailure)
        assertTrue(dao.plies.isEmpty())
        dao.upsertPly(PlyAnalysisEntity(1, 0, fens[0], "f2f3", "f3", null, null, null, "", 0, null))
        assertTrue(AnalysisRunner(dao, {}, { f, _ -> script.getValue(f) }).analyse(game()).isSuccess)
        assertNotNull(dao.plies[0]!!.cp)
    }

    @Test fun savedRowForOtherPositionIsReanalysed() = runTest {
        val dao = FakeDao()
        dao.upsertPly(PlyAnalysisEntity(1, 1, "wrong fen w - - 0 1", "e7e5", "e5", 999, null, null, "", 1, null))
        assertTrue(AnalysisRunner(dao, {}, { f, _ -> script.getValue(f) }).analyse(game()).isSuccess)
        assertEquals(fens[1], dao.plies[1]!!.fen)
    }

    @Test fun emptyGameFails() = runTest {
        assertTrue(AnalysisRunner(FakeDao(), {}, { f, _ -> error("unused") }).analyse(game(pgn = "*")).isFailure)
    }

    @Test fun unreplayableGameFailsCleanly() = runTest {
        val r = AnalysisRunner(FakeDao(), {}, { f, _ -> error("unused") }).analyse(game(pgn = "1. Ke5 *"))
        assertTrue(r.isFailure)
        assertTrue(AnalysisRunner(FakeDao(), {}, { f, _ -> error("unused") }).analyse(game(rules = "chess960")).isFailure)
    }

    @Test fun deeperRunRecomputesEveryPlyWithRequestedLimits() = runTest {
        val dao = FakeDao()
        AnalysisRunner(dao, {}, { f, _ -> script.getValue(f) }).analyse(game())
        val seen = mutableListOf<SearchLimits>()
        assertTrue(AnalysisRunner(dao, {}, { f, l -> seen += l; script.getValue(f) }).analyse(game(), SearchLimits.DEEP).isSuccess)
        assertEquals(List(5) { SearchLimits.DEEP }, seen)
        assertEquals(SearchLimits.DEEP.depth, dao.game!!.depth)
    }

    @Test fun shallowerRunAfterDeepReusesAndDeepRunResumes() = runTest {
        val dao = FakeDao()
        AnalysisRunner(dao, {}, { f, _ -> script.getValue(f) }).analyse(game(), SearchLimits.DEEP)
        var calls = 0
        assertTrue(AnalysisRunner(dao, {}, { f, _ -> calls++; script.getValue(f) }).analyse(game()).isSuccess)
        assertTrue(AnalysisRunner(dao, {}, { f, _ -> calls++; script.getValue(f) }).analyse(game(), SearchLimits.DEEP).isSuccess)
        assertEquals(0, calls)
        assertEquals(SearchLimits.DEEP.depth, dao.game!!.depth) // reusing deep rows keeps the deep label
    }

    private suspend fun killAfter2(dao: FakeDao, limits: SearchLimits) {
        var n = 0
        try {
            AnalysisRunner(dao, {}, { f, _ -> if (n++ == 2) throw CancellationException() else script.getValue(f) }).analyse(game(), limits)
            fail()
        } catch (_: CancellationException) {}
    }

    @Test fun killedQuickToDeepRunRecomputesEveryPlyOnResume() = runTest {
        val dao = FakeDao()
        AnalysisRunner(dao, {}, { f, _ -> script.getValue(f) }).analyse(game())
        killAfter2(dao, SearchLimits.DEEP)
        assertEquals(SearchLimits.REVIEW.depth, dao.game!!.depth)
        val seen = mutableListOf<String>()
        assertTrue(AnalysisRunner(dao, {}, { f, _ -> seen += f; script.getValue(f) }).analyse(game(), SearchLimits.DEEP).isSuccess)
        assertEquals(fens, seen)
        assertEquals(SearchLimits.DEEP.depth, dao.game!!.depth)
    }

    @Test fun killedSameDepthRerunResumesSavedPlies() = runTest {
        val dao = FakeDao()
        AnalysisRunner(dao, {}, { f, _ -> script.getValue(f) }).analyse(game())
        (0..2).forEach { dao.plies.remove(it) } // only plies 3 and 4 remain from the earlier run
        killAfter2(dao, SearchLimits.REVIEW)
        val seen = mutableListOf<String>()
        assertTrue(AnalysisRunner(dao, {}, { f, _ -> seen += f; script.getValue(f) }).analyse(game()).isSuccess)
        assertEquals(listOf(fens[2]), seen) // plies 0, 1, 3, 4 were saved
    }

    @Test fun killedFirstRunResumesSavedPlies() = runTest {
        val dao = FakeDao()
        killAfter2(dao, SearchLimits.REVIEW)
        val seen = mutableListOf<String>()
        assertTrue(AnalysisRunner(dao, {}, { f, _ -> seen += f; script.getValue(f) }).analyse(game()).isSuccess)
        assertEquals(fens.drop(2), seen)
    }

    private fun run(pgn: String, evals: List<EngineEval>): FakeDao {
        val fs = replayPgn(pgn).let { p -> p.map { it.fenBefore } + p.last().fenAfter }
        val byFen = evals.withIndex().associate { (i, e) -> fs[i] to e }
        val dao = FakeDao()
        runTest { AnalysisRunner(dao, {}, { f, _ -> byFen.getValue(f) }).analyse(game(pgn)) }
        return dao
    }

    @Test fun mateIsBestOnlyWhenTheNextRowIsMated() {
        // Black mates in 3 next (mate = -3, not 0): the move did not give mate, so the drop decides.
        val inN = run("1. e4 e5", listOf(EngineEval(0, null, "d2d4", listOf("d2d4"), 16), EngineEval(null, -3, "e7e5", listOf("e7e5"), 16), EngineEval(null, 1, "d2d4", listOf("d2d4"), 16)))
        assertEquals("BLUNDER", inN.plies[0]!!.classification)
        // Stalemate-like cp = 0 next row: not a mate.
        val stale = run("1. e4 e5", listOf(EngineEval(900, null, "d2d4", listOf("d2d4"), 16), EngineEval(0, null, "e7e5", listOf("e7e5"), 16), EngineEval(0, null, "d2d4", listOf("d2d4"), 16)))
        assertEquals("BLUNDER", stale.plies[0]!!.classification)
        // mate = 0 next row: the move gave mate, always best.
        val mated = run("1. e4 e5", listOf(EngineEval(0, null, "d2d4", listOf("d2d4"), 16), EngineEval(null, 0, null, emptyList(), 0), EngineEval(0, null, "d2d4", listOf("d2d4"), 16)))
        assertEquals("BEST", mated.plies[0]!!.classification)
    }
}
