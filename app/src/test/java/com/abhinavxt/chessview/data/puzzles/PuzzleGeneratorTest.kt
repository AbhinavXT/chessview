package com.abhinavxt.chessview.data.puzzles

import com.abhinavxt.chessview.data.database.AnalysisDao
import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.OpeningCardDao
import com.abhinavxt.chessview.data.database.OpeningCardEntity
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import com.abhinavxt.chessview.data.database.PuzzleDao
import com.abhinavxt.chessview.data.database.PuzzleEntity
import com.abhinavxt.chessview.engine.EngineCrashedException
import com.abhinavxt.chessview.engine.EngineEval
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PuzzleGeneratorTest {
    private val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
    private val blackFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR b KQkq - 0 1"
    private val game = GameEntity(
        id = 1, url = "u", pgn = "", endTime = 0, timeClass = "rapid", timeControl = "600", rules = "chess", rated = true,
        initialFen = start, finalFen = start, whiteUsername = "2im2im", whiteRating = 0, whiteResult = "",
        blackUsername = "opp", blackRating = 0, blackResult = "", whiteAccuracy = null, blackAccuracy = null,
        archiveUrl = "", importedAt = 0,
    )

    private fun ply(n: Int, fen: String, cp: Int, cls: String?, move: String? = "e2e4") =
        PlyAnalysisEntity(1, n, fen, move, null, cp, null, "d2d4", "", 10, cls)

    // ply 0: my blunder; ply 1 follows; ply 2: my blunder; ply 3 follows; final ply has no move
    private val plies = listOf(
        ply(0, start, 100, "BLUNDER"), ply(1, blackFen, -400, "GOOD"),
        ply(2, "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 1", 100, "MISTAKE", "a2a3"), ply(3, blackFen, -300, "GOOD"),
        ply(4, start, 0, null, null),
    )

    private class FakeAnalysis(val plies: List<PlyAnalysisEntity>, val completed: List<Long> = listOf(1)) : AnalysisDao {
        override fun observePlies(gameId: Long) = TODO()
        override suspend fun plies(gameId: Long) = plies
        override suspend fun upsertPly(ply: PlyAnalysisEntity) = TODO()
        override suspend fun upsertPlies(plies: List<PlyAnalysisEntity>) = TODO()
        override fun observeGameAnalysis(gameId: Long) = TODO()
        override suspend fun completedGameIds() = completed
        override suspend fun gameAnalysis(gameId: Long) = TODO()
        override suspend fun completedGameIdsBelow(version: Int) = TODO()
        override suspend fun setClassifierVersion(gameId: Long, version: Int) = TODO()
        override suspend fun upsertGameAnalysis(analysis: com.abhinavxt.chessview.data.database.GameAnalysisEntity) = TODO()
    }

    private class FakePuzzles : PuzzleDao {
        var rows = listOf<PuzzleEntity>()
        var writes = 0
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
        ) = TODO()
        override suspend fun setReason(gameId: Long, ply: Int, reason: String?) = TODO()
        override suspend fun deleteStaleUnattempted(gameId: Long, keep: List<Int>) = TODO()
        override suspend fun replaceForGame(gameId: Long, fresh: List<PuzzleEntity>) { writes++; rows = fresh }
    }

    private fun ev(cp: Int, best: String) = EngineEval(cp, null, best, listOf(best, "x"), 12)
    private val unique = listOf(ev(100, "g1f3"), ev(-200, "a2a4"), ev(-300, "b2b4")) // 1 accepted
    private val crowded = listOf(ev(100, "g1f3"), ev(98, "d2d4"), ev(96, "c2c4")) // 3 accepted

    @Test fun puzzlesForEveryTrackedPlayerOnTheGame() = runBlocking {
        val shared = game.copy(blackUsername = "Opp")
        val lines = { _: String -> unique }
        val both = FakePuzzles()
        PuzzleGenerator(FakeAnalysis(plies2), both, { setOf("2im2im", "opp") }, lines).generate(shared)
        assertEquals(listOf(0, 1, 2, 3), both.rows.map { it.ply }.sorted())
        val onlyMe = FakePuzzles()
        PuzzleGenerator(FakeAnalysis(plies2), onlyMe, { setOf("2im2im") }, lines).generate(shared)
        assertEquals(listOf(0, 2), onlyMe.rows.map { it.ply }.sorted())
        val stranger = FakePuzzles()
        PuzzleGenerator(FakeAnalysis(plies2), stranger, { setOf("someone") }, lines).generate(shared)
        assertTrue(stranger.rows.isEmpty())
    }

    // plies 0 and 2 are White (me) blunders, 1 and 3 Black blunders
    private val plies2 = listOf(
        ply(0, start, 100, "BLUNDER"), ply(1, blackFen, 300, "BLUNDER", "e7e5"),
        ply(2, "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 1", 100, "MISTAKE", "a2a3"), ply(3, blackFen, 300, "BLUNDER", "e7e5"),
        ply(4, start, 0, null, null),
    )

    @Test fun scriptedGameGivesExpectedPuzzles() = runBlocking {
        val db = FakePuzzles()
        val logs = mutableListOf<String>()
        var n = 0
        // first candidate unique, second crowded -> dropped
        PuzzleGenerator(FakeAnalysis(plies), db, { setOf("2im2im") }, { if (n++ == 0) unique else crowded }, log = { logs += it }).generate(game)
        assertEquals(listOf(0), db.rows.map { it.ply })
        assertEquals("g1f3", db.rows[0].solution)
        assertEquals("g1f3", db.rows[0].accepted)
        assertEquals("g1f3 x", db.rows[0].pv)
        assertEquals(puzzleTags(plies, 0, null).third, db.rows[0].cause)
        assertNotNull(db.rows[0].cause) // a flaw always gets a cause (UNKNOWN at worst)
        assertTrue(logs.single().contains("2 candidates, 1 kept"))
    }

    @Test fun nonFlawHasNoCause() {
        assertNull(puzzleTags(plies, 1, null).third) // GOOD move
        assertNull(puzzleTags(plies, 4, null).third) // no next row
    }

    @Test fun secondGenerateMakesNoLinesCalls() = runBlocking {
        val db = FakePuzzles()
        var calls = 0
        val g = PuzzleGenerator(FakeAnalysis(plies), db, { setOf("2im2im") }, { calls++; unique })
        g.generate(game)
        val first = calls
        assertEquals(2, first)
        g.generate(game)
        assertEquals(first, calls)
        assertEquals(2, db.rows.size)
    }

    @Test fun lineOneEqualToPlayedIsDropped() = runBlocking {
        val db = FakePuzzles()
        PuzzleGenerator(FakeAnalysis(plies), db, { setOf("2im2im") }, { listOf(ev(100, "e2e4"), ev(-200, "a2a4")) }).generate(game)
        assertEquals(listOf(2), db.rows.map { it.ply }) // ply 2 played a2a3, ply 0 played e2e4
    }

    @Test fun playedNeverAccepted() = runBlocking {
        val db = FakePuzzles()
        var n = 0
        // ply 0 played e2e4, which sits as line 2 within ACCEPT of the best line
        val withPlayed = listOf(ev(100, "g1f3"), ev(99, "e2e4"), ev(-300, "b2b4"))
        PuzzleGenerator(FakeAnalysis(plies), db, { setOf("2im2im") }, { if (n++ == 0) withPlayed else unique }).generate(game)
        val p0 = db.rows.single { it.ply == 0 }
        assertEquals("e2e4", p0.played)
        assertEquals("g1f3", p0.accepted)
    }

    @Test fun crashRetriedOnceThenThrowsWithNothingWritten() = runBlocking {
        val db = FakePuzzles()
        var calls = 0
        val ok = PuzzleGenerator(FakeAnalysis(plies), db, { setOf("2im2im") }, { if (calls++ == 0) throw EngineCrashedException("x") else unique })
        ok.generate(game)
        assertEquals(2, db.rows.size)

        val db2 = FakePuzzles()
        var c2 = 0
        val bad = PuzzleGenerator(FakeAnalysis(plies), db2, { setOf("2im2im") }, { if (c2++ < 2) throw EngineCrashedException("x") else unique })
        try { bad.generate(game); fail() } catch (_: EngineCrashedException) {}
        assertEquals(0, db2.writes)
    }

    @Test fun incompleteAnalysisDoesNothing() = runBlocking {
        val db = FakePuzzles()
        val partial = plies.map { if (it.ply == 1) it.copy(classification = null) else it }
        PuzzleGenerator(FakeAnalysis(partial), db, { setOf("2im2im") }, { throw AssertionError("engine must not be called") }).generate(game)
        assertEquals(0, db.writes)
    }

    @Test fun backfillSkipsIncompleteAndContinuesAfterFailure() = runBlocking {
        val db = FakePuzzles()
        val g2 = game.copy(id = 2)
        val g3 = game.copy(id = 3)
        var first = true
        val gen = PuzzleGenerator(FakeAnalysis(plies, completed = listOf(1, 3)), db, { setOf("2im2im") }, {
            if (first) { first = false; throw IllegalStateException("boom") }
            unique
        })
        gen.backfill(listOf(game, g2, g3))
        // game 1 failed (nothing written), game 2 skipped, game 3 generated
        assertEquals(1, db.writes)
    }

    private class FakeCards : OpeningCardDao {
        val rows = mutableMapOf<Pair<String, String>, OpeningCardEntity>()
        val endTimes = mutableMapOf<Long, Long>() // gameId -> endTime
        override suspend fun due(now: Long, username: String, limit: Int) = TODO()
        override fun observeDueCount(now: Long, username: String) = TODO()
        override suspend fun recordResult(username: String, fen: String, failed: Int, result: String, now: Long, box: Int, dueAt: Long) = TODO()
        override suspend fun insertNew(cards: List<OpeningCardEntity>) { cards.forEach { rows.putIfAbsent(it.username to it.fen, it) } }
        override suspend fun updateContent(username: String, fen: String, path: String, played: String, accepted: String, classification: String, gameId: Long, ply: Int, endTime: Long) {
            rows[username to fen]?.takeIf { (endTimes[it.gameId] ?: 0L) <= endTime }?.let { rows[username to fen] = it.copy(path = path, played = played, accepted = accepted, classification = classification, gameId = gameId, ply = ply) }
        }
    }

    @Test fun openingCardIsKeptOncePerPositionAndRegenerationKeepsProgress() = runBlocking {
        val cards = FakeCards()
        val gen = PuzzleGenerator(FakeAnalysis(plies), FakePuzzles(), { setOf("2im2im") }, { unique }, openingCards = cards)
        gen.generate(game)
        assertEquals(1, cards.rows.size)
        val key = "2im2im" to start
        cards.rows[key] = cards.rows.getValue(key).copy(box = 3, dueAt = 99, attempts = 2)
        cards.endTimes[1] = 10; cards.endTimes[7] = 20
        gen.generate(game.copy(id = 7, endTime = 20)) // same position from a newer game
        gen.generate(game) // the older game must not take it back
        val c = cards.rows.getValue(key)
        assertEquals(1, cards.rows.size)
        assertEquals(7L, c.gameId)
        assertEquals(3, c.box); assertEquals(99L, c.dueAt); assertEquals(2, c.attempts)
    }
}
