package com.abhinavxt.chessview.data.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlayerDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: PlayerDao

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        dao = db.playerDao()
    }

    @After fun tearDown() = db.close()

    private fun game(url: String, white: String, black: String) = GameEntity(
        url = url, pgn = "1. e4 e5", endTime = 1, timeClass = "rapid", timeControl = "600", rules = "chess",
        rated = true, initialFen = "start", finalFen = "end",
        whiteUsername = white, whiteRating = 1000, whiteResult = "win",
        blackUsername = black, blackRating = 1000, blackResult = "resigned",
        whiteAccuracy = null, blackAccuracy = null, archiveUrl = "arch", importedAt = 0,
    )

    private fun puzzle(gameId: Long, ply: Int, mover: String) = PuzzleEntity(
        gameId = gameId, ply = ply, fen = "x $mover - - 0 1", played = "a2a3", classification = "BLUNDER", winDrop = 30.0,
        solution = "e2e4", accepted = "e2e4", pv = "e2e4", createdAt = 1,
    )

    private suspend fun analyse(gameId: Long) {
        db.analysisDao().upsertPly(PlyAnalysisEntity(gameId, 1, "fen", "e2e4", "e4", 30, null, "e7e5", "e7e5", 18, "best"))
    }

    @Test fun insertIgnoresDuplicatesAndObserveAllOrders() = runBlocking {
        dao.insert(PlayerEntity("b", 2)); dao.insert(PlayerEntity("a", 1))
        assertEquals(-1L, dao.insert(PlayerEntity("a", 5)))
        assertEquals(listOf("a", "b"), dao.observeAll().first().map { it.username })
    }

    @Test fun observeGamesIsCaseInsensitive() = runBlocking {
        db.gameDao().insertGames(listOf(game("u1", "2Im2im", "x"), game("u2", "y", "z")))
        assertEquals(listOf("u1"), db.gameDao().observeGames("2IM2IM").first().map { it.url })
    }

    @Test fun removePlayerKeepsSharedDataAndDeletesOnlyTheirs() = runBlocking {
        val g = db.gameDao()
        val ids = g.insertGames(listOf(game("bonly", "B", "x"), game("shared", "2im2im", "B"), game("aonly", "2im2im", "y")))
        val (bOnly, shared, aOnly) = ids
        ids.forEach { analyse(it) }
        db.puzzleDao().insertNew(
            listOf(puzzle(bOnly, 2, "w"), puzzle(shared, 2, "b"), puzzle(shared, 3, "w"), puzzle(aOnly, 2, "w")),
        )
        // "shared": white 2im2im, black B. Ply 3 puzzle: white mover = owner's; ply 2 puzzle: black mover = B's.
        db.analysisDao().upsertGameAnalysis(GameAnalysisEntity(bOnly, "sf", 18, 1))
        dao.insert(PlayerEntity("b", 1))
        g.upsertArchive(ArchiveEntity("https://api.chess.com/pub/player/b/games/2024/01", "e", 1))
        g.upsertArchive(ArchiveEntity("https://api.chess.com/pub/player/2im2im/games/2024/01", "e", 1))

        dao.removePlayer("B", keep = listOf("2im2im"))

        assertEquals(listOf("aonly", "shared"), g.observeGames("2im2im").first().map { it.url }.sorted())
        assertEquals(0, g.observeGames("b").first().filter { it.url == "bonly" }.size)
        assertEquals(emptyList<PlyAnalysisEntity>(), db.analysisDao().plies(bOnly))
        assertEquals(1, db.analysisDao().plies(shared).size)
        assertEquals(listOf(3), db.puzzleDao().forGame(shared).map { it.ply })
        assertEquals(emptyList<PuzzleEntity>(), db.puzzleDao().forGame(bOnly))
        assertEquals(1, db.puzzleDao().forGame(aOnly).size)
        assertEquals(listOf("https://api.chess.com/pub/player/2im2im/games/2024/01"), g.archives().map { it.url })
        assertEquals(emptyList<PlayerEntity>(), dao.observeAll().first())
    }

    @Test fun removingAPlayerWithUnderscoreLeavesLookalikeArchives() = runBlocking {
        val g = db.gameDao()
        dao.insert(PlayerEntity("a_b", 1))
        g.upsertArchive(ArchiveEntity("https://api.chess.com/pub/player/a_b/games/2024/01", null, 1))
        g.upsertArchive(ArchiveEntity("https://api.chess.com/pub/player/axb/games/2024/01", null, 1))
        dao.removePlayer("a_b", keep = listOf("2im2im"))
        assertEquals(listOf("https://api.chess.com/pub/player/axb/games/2024/01"), g.archives().map { it.url })
    }

    @Test fun removePlayerLeavesUnrelatedGamesAndDeletesOnlyTheirs() = runBlocking {
        val g = db.gameDao()
        val (xy, bz) = g.insertGames(listOf(game("xy", "X", "Y"), game("bz", "B", "Z")))
        analyse(xy); analyse(bz)
        db.puzzleDao().insertNew(listOf(puzzle(xy, 2, "w"), puzzle(bz, 2, "b"), puzzle(bz, 3, "w")))
        dao.insert(PlayerEntity("b", 1))

        dao.removePlayer("B", keep = listOf("2im2im"))

        assertEquals(1, db.analysisDao().plies(xy).size)
        assertEquals(1, db.puzzleDao().forGame(xy).size)
        assertEquals(emptyList<PlyAnalysisEntity>(), db.analysisDao().plies(bz))
        assertEquals(emptyList<PuzzleEntity>(), db.puzzleDao().forGame(bz))
        assertEquals(listOf("xy"), g.observeGames("x").first().map { it.url })
        assertEquals(emptyList<GameEntity>(), g.observeGames("z").first())
    }

    @Test fun removingAnUntrackedUsernameDeletesNothing() = runBlocking {
        val g = db.gameDao()
        val (own, q) = g.insertGames(listOf(game("own", "2im2im", "y"), game("q", "Q", "z")))
        analyse(own); analyse(q)
        db.puzzleDao().insertNew(listOf(puzzle(own, 2, "w"), puzzle(q, 2, "w")))
        g.upsertArchive(ArchiveEntity("https://api.chess.com/pub/player/2im2im/games/2024/01", null, 1))

        dao.removePlayer("2im2im", keep = emptyList())
        dao.removePlayer("Q", keep = listOf("2im2im"))

        assertEquals(1, db.analysisDao().plies(own).size)
        assertEquals(1, db.analysisDao().plies(q).size)
        assertEquals(1, db.puzzleDao().forGame(own).size)
        assertEquals(1, db.puzzleDao().forGame(q).size)
        assertEquals(1, g.archives().size)
        assertEquals(1, g.observeGames("q").first().size)
    }
}
