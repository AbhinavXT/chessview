package com.abhinavxt.chessview.data.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PuzzleDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: PuzzleDao

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        dao = db.puzzleDao()
    }

    @After fun tearDown() = db.close()

    private fun game(url: String, white: String, black: String) = GameEntity(
        url = url, pgn = "1. e4 e5", endTime = 1, timeClass = "rapid", timeControl = "600", rules = "chess",
        rated = true, initialFen = "start", finalFen = "end",
        whiteUsername = white, whiteRating = 1000, whiteResult = "win",
        blackUsername = black, blackRating = 1000, blackResult = "resigned",
        whiteAccuracy = null, blackAccuracy = null, archiveUrl = "arch", importedAt = 0,
    )

    private fun puzzle(ply: Int, solution: String = "e2e4", gameId: Long = 1) = PuzzleEntity(
        gameId = gameId, ply = ply, fen = "fen$ply", played = "a2a3", classification = "BLUNDER", winDrop = 30.0,
        solution = solution, accepted = solution, pv = solution, createdAt = 1,
    )

    @Test fun replaceForGameTwiceGivesSameRows() = runBlocking {
        val fresh = listOf(puzzle(3), puzzle(5))
        dao.replaceForGame(1, fresh)
        dao.replaceForGame(1, fresh)
        assertEquals(fresh, dao.forGame(1).sortedBy { it.ply })
    }

    @Test fun progressSurvivesContentUpdate() = runBlocking {
        dao.replaceForGame(1, listOf(puzzle(3)))
        dao.recordResult(1, 3, failed = 1, result = "FAILED", now = 50, box = 0, dueAt = 50)
        dao.replaceForGame(1, listOf(puzzle(3, solution = "d2d4")))
        val p = dao.forGame(1).single()
        assertEquals("d2d4", p.solution)
        assertEquals(1, p.attempts)
        assertEquals(1, p.failures)
        assertEquals("FAILED", p.lastResult)
        assertEquals(50L, p.lastAttemptAt)
    }

    @Test fun myReasonSurvivesRegenerationAndCauseIsRewritten() = runBlocking {
        dao.replaceForGame(1, listOf(puzzle(3)))
        dao.setReason(1, 3, "SHORT_OF_TIME")
        dao.replaceForGame(1, listOf(puzzle(3).copy(cause = "HUNG_PIECE")))
        val p = dao.forGame(1).single()
        assertEquals("SHORT_OF_TIME", p.myReason)
        assertEquals("HUNG_PIECE", p.cause)
    }

    @Test fun staleUnattemptedDeletedAttemptedKept() = runBlocking {
        dao.replaceForGame(1, listOf(puzzle(3), puzzle(5), puzzle(7)))
        dao.recordResult(1, 5, failed = 0, result = "SOLVED", now = 10, box = 1, dueAt = 99)
        dao.replaceForGame(1, listOf(puzzle(3)))
        assertEquals(listOf(3, 5), dao.forGame(1).map { it.ply }.sorted())
    }

    @Test fun reimportOfExistingGameLeavesPuzzlesIntact() = runBlocking {
        val g = GameEntity(
            url = "u1", pgn = "1. e4 e5", endTime = 1, timeClass = "rapid", timeControl = "600", rules = "chess",
            rated = true, initialFen = "start", finalFen = "end",
            whiteUsername = "a", whiteRating = 1000, whiteResult = "win",
            blackUsername = "b", blackRating = 1000, blackResult = "resigned",
            whiteAccuracy = null, blackAccuracy = null, archiveUrl = "arch", importedAt = 0,
        )
        val id = db.gameDao().insertGames(listOf(g)).single()
        dao.replaceForGame(id, listOf(puzzle(3, gameId = id)))
        db.gameDao().insertGames(listOf(g))
        assertEquals(1, dao.forGame(id).size)
    }

    @Test fun dueAndStatsAreScopedToThePlayerWhoMoves() = runBlocking {
        val id = db.gameDao().insertGames(listOf(game("u1", "A2", "b"))).single() // stored case differs from the query
        val white = puzzle(3, gameId = id).copy(fen = "x w - - 0 1") // A to move
        val black = puzzle(4, gameId = id).copy(fen = "x b - - 0 1") // b to move
        dao.replaceForGame(id, listOf(white, black))
        dao.recordResult(id, 4, failed = 0, result = "SOLVED", now = 10, box = 1, dueAt = 1000)
        assertEquals(listOf(3), dao.due(100, 10, "a2").map { it.ply })
        assertEquals(PuzzleStats(total = 1, due = 1, solved = 0, failed = 0), dao.observeStats(100, "a2").first())
        assertEquals(PuzzleStats(total = 1, due = 0, solved = 1, failed = 0), dao.observeStats(100, "B").first())
        assertEquals(PuzzleStats(total = 0, due = 0, solved = 0, failed = 0), dao.observeStats(100, "nobody").first())
    }

    @Test fun dueReviewsAreTriedDueAndMineOnly() = runBlocking {
        val id = db.gameDao().insertGames(listOf(game("u1", "a", "b"))).single()
        val tried = puzzle(3, gameId = id).copy(fen = "x w - - 0 1")
        val fresh = puzzle(5, gameId = id).copy(fen = "x w - - 0 1")
        val later = puzzle(7, gameId = id).copy(fen = "x w - - 0 1")
        val theirs = puzzle(4, gameId = id).copy(fen = "x b - - 0 1")
        dao.replaceForGame(id, listOf(tried, fresh, later, theirs))
        dao.recordResult(id, 3, failed = 1, result = "FAILED", now = 10, box = 0, dueAt = 50)
        dao.recordResult(id, 7, failed = 0, result = "SOLVED", now = 10, box = 1, dueAt = 5000)
        dao.recordResult(id, 4, failed = 1, result = "FAILED", now = 10, box = 0, dueAt = 50)
        assertEquals(listOf(3), dao.dueReviews(100, 10, "a").map { it.ply }) // never-tried and not-yet-due are left out
        assertEquals(1, dao.observeDueReviewCount(100, "a").first())
        assertEquals(1, dao.observeDueReviewCount(100, "b").first())
        assertEquals(0, dao.observeDueReviewCount(40, "a").first())
        assertEquals(0, dao.observeDueReviewCount(100, "nobody").first())
    }
}
