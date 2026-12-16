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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GameDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: GameDao

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        dao = db.gameDao()
    }

    @After fun tearDown() = db.close()

    private fun game(url: String, endTime: Long) = GameEntity(
        url = url, pgn = "1. e4 e5", endTime = endTime, timeClass = "rapid", timeControl = "600", rules = "chess",
        rated = true, initialFen = "start", finalFen = "end",
        whiteUsername = "a", whiteRating = 1000, whiteResult = "win",
        blackUsername = "b", blackRating = 1000, blackResult = "resigned",
        whiteAccuracy = null, blackAccuracy = 90.5, archiveUrl = "arch", importedAt = 0,
    )

    @Test fun insertAndObserveNewestFirst() = runBlocking {
        dao.insertGames(listOf(game("u1", 100), game("u2", 300), game("u3", 200)))
        assertEquals(listOf("u2", "u3", "u1"), dao.observeGames("a").first().map { it.url })
        assertTrue(dao.observeSignature("a").first().startsWith("3:"))
    }

    @Test fun listRowsCarryOnlyEcoEcoUrlAndTermination() = runBlocking {
        val hdr = "[Event \"x\"]\r\n[ECO \"B01\"]\r\n[ECOUrl \"https://www.chess.com/openings/Scandinavian-Defense\"]\r\n[Termination \"a won\"]\r\n\r\n1. e4 d5"
        dao.insertGames(listOf(game("u1", 100).copy(pgn = hdr), game("u2", 200).copy(pgn = "[ECO \"C20\"]"), game("u3", 50)))
        val rows = dao.observeGames("a").first().associate { it.url to it.pgn }
        assertEquals("[ECO \"B01\"]\n[ECOUrl \"https://www.chess.com/openings/Scandinavian-Defense\"]\n[Termination \"a won\"]\n", rows["u1"])
        assertEquals("[ECO \"C20\"]\n", rows["u2"])
        assertEquals("", rows["u3"])
        assertEquals(hdr, dao.pgn(dao.observeGames("a").first().first { it.url == "u1" }.id))
    }

    @Test fun listRowKeepsTagValuesWithEscapedQuoteAndBracket() = runBlocking {
        val tag = "[Termination \"a \\\"won]\\\" b\"]"
        dao.insertGames(listOf(game("u1", 100).copy(pgn = "[ECO \"B01\"]\r\n$tag\r\n\r\n1. e4")))
        assertEquals("[ECO \"B01\"]\n$tag\n", dao.observeGames("a").first().single().pgn)
    }

    @Test fun duplicateUrlIsIgnoredAndReported() = runBlocking {
        dao.insertGames(listOf(game("u1", 100)))
        val ids = dao.insertGames(listOf(game("u1", 100), game("u2", 200)))
        assertEquals(-1L, ids[0])
        assertTrue(ids[1] > 0)
        assertTrue(dao.observeSignature("a").first().startsWith("2:"))
    }

    @Test fun saveMonthCountsNewGamesAndStoresEtag() = runBlocking {
        dao.insertGames(listOf(game("u2", 200)))
        assertEquals(1, dao.saveMonth(ArchiveEntity("arch", "e", 1), listOf(game("u2", 200), game("u3", 300))))
        assertTrue(dao.observeSignature("a").first().startsWith("2:"))
        assertEquals("e", dao.archives().single { it.url == "arch" }.etag)
    }

    @Test fun archiveEtagUpsert() = runBlocking {
        assertEquals(0, dao.archives().size)
        dao.upsertArchive(ArchiveEntity("arch", "e1", 1))
        dao.upsertArchive(ArchiveEntity("arch", "e2", 2))
        dao.upsertArchive(ArchiveEntity("arch2", null, 3))
        val m = dao.archives().associateBy { it.url }
        assertEquals("e2", m["arch"]?.etag)
        assertNull(m["arch2"]?.etag)
    }

    @Test fun unanalysedIsNewestFirstStandardOnlyAndSkipsCompleted() = runBlocking {
        dao.insertGames(listOf(game("u1", 100), game("u2", 300), game("u3", 200), game("u4", 400).copy(rules = "chess960"), game("u5", 250)))
        val ids = dao.observeGames("a").first().associate { it.url to it.id }
        val a = db.analysisDao()
        a.upsertGameAnalysis(GameAnalysisEntity(ids.getValue("u2"), "sf", 12, 1))
        a.upsertGameAnalysis(GameAnalysisEntity(ids.getValue("u5"), "sf", 12, null))
        assertEquals(listOf("u5", "u3"), dao.unanalysed("a", 2).map { it.url })
        assertEquals(listOf("u5", "u3", "u1"), dao.unanalysed("A", 20).map { it.url })
        assertEquals(emptyList<String>(), dao.unanalysed("nobody", 20).map { it.url })
    }
}
