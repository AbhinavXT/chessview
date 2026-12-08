package com.abhinavxt.chessview.data

import com.abhinavxt.chessview.data.chesscom.Accuracies
import com.abhinavxt.chessview.data.chesscom.ChessComApi
import com.abhinavxt.chessview.data.chesscom.ChessComGame
import com.abhinavxt.chessview.data.chesscom.ChessComJson
import com.abhinavxt.chessview.data.chesscom.ChessComPlayer
import com.abhinavxt.chessview.data.chesscom.Fetched
import com.abhinavxt.chessview.data.database.ArchiveEntity
import com.abhinavxt.chessview.data.database.GameDao
import com.abhinavxt.chessview.data.database.GameEntity
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

private fun game(url: String, pgn: String? = "1. e4", acc: Accuracies? = null) = ChessComGame(
    url = url, pgn = pgn, endTime = 1, timeClass = "rapid", timeControl = "600", fen = "f",
    white = ChessComPlayer("me", 1500, "win"), black = ChessComPlayer("op", 1400, "resigned"), accuracies = acc,
)

private class FakeApi(
    val months: Map<String, List<ChessComGame>>,
    val failOn: String? = null,
    val failure: Exception = IOException("offline"),
) : ChessComApi {
    val etagsSeen = mutableMapOf<String, String?>()
    override suspend fun archiveUrls(username: String) = months.keys.toList()
    override suspend fun monthGames(archiveUrl: String, etag: String?): Fetched<List<ChessComGame>> {
        etagsSeen[archiveUrl] = etag
        if (archiveUrl == failOn) throw failure
        return if (etag == "e") Fetched.NotModified else Fetched.Fresh(months.getValue(archiveUrl), "e")
    }
}

private class FakeDao : GameDao {
    val games = linkedMapOf<String, GameEntity>()
    val archives = mutableMapOf<String, ArchiveEntity>()
    override fun observeGames(): Flow<List<GameEntity>> = flowOf(games.values.toList())
    override fun observeCount(): Flow<Int> = flowOf(games.size)
    override suspend fun archives() = archives.values.toList()
    override suspend fun insertGames(games: List<GameEntity>) = games.map {
        if (this.games.containsKey(it.url)) -1L else { this.games[it.url] = it; this.games.size.toLong() }
    }
    override suspend fun upsertArchive(archive: ArchiveEntity) { archives[archive.url] = archive }
}

class GameRepositoryTest {
    private val months = mapOf("m1" to listOf(game("a"), game("b")), "m2" to listOf(game("c")))

    @Test fun firstImportStoresGamesThenReimportAddsZero() = runTest {
        val dao = FakeDao(); val repo = GameRepository(FakeApi(months), dao)
        assertEquals(3, repo.importGames("me"))
        assertEquals(0, repo.importGames("me"))
        assertEquals(3, dao.games.size)
    }

    @Test fun reimportSendsStoredEtagAndKeepsGamesWhenFreshDataIsDuplicate() = runTest {
        val dao = FakeDao(); val api = FakeApi(months)
        GameRepository(api, dao).importGames("me")
        // Fake ETag "e" means NotModified; drop m1's etag to force a fresh body with duplicates.
        dao.archives["m1"] = ArchiveEntity("m1", null, 0)
        assertEquals(0, GameRepository(api, dao).importGames("me"))
        assertEquals("e", api.etagsSeen["m2"])
        assertEquals(3, dao.games.size)
    }

    @Test fun networkErrorKeepsEarlierMonths() = runTest {
        val dao = FakeDao()
        try { GameRepository(FakeApi(months, failOn = "m2"), dao).importGames("me"); fail() } catch (e: IOException) {}
        assertEquals(setOf("a", "b"), dao.games.keys)
        assertEquals(setOf("m1"), dao.archives.keys)
    }

    @Test fun parseErrorIsReportedAsIOException() = runTest {
        val dao = FakeDao()
        val bad = kotlinx.serialization.SerializationException("bad json")
        try { GameRepository(FakeApi(months, failOn = "m2", failure = bad), dao).importGames("me"); fail() }
        catch (e: IOException) { assertTrue(e.cause is kotlinx.serialization.SerializationException) }
        assertEquals(2, dao.games.size)
    }

    @Test fun realParseFailureIsWrapped() = runTest {
        val api = object : ChessComApi {
            override suspend fun archiveUrls(username: String) = ChessComJson.parseArchives("not json")
            override suspend fun monthGames(archiveUrl: String, etag: String?) = Fetched.NotModified
        }
        try { GameRepository(api, FakeDao()).importGames("me"); fail() } catch (e: IOException) {}
    }

    @Test fun gameWithoutPgnIsSkipped() = runTest {
        val dao = FakeDao()
        val api = FakeApi(mapOf("m1" to listOf(game("a", pgn = null), game("b"))))
        assertEquals(1, GameRepository(api, dao).importGames("me"))
    }

    @Test fun toEntityMapsFields() {
        val e = game("u", acc = Accuracies(90.5, 80.0)).toEntity("m1", 7)!!
        assertEquals("me", e.whiteUsername); assertEquals(1400, e.blackRating)
        assertEquals(90.5, e.whiteAccuracy!!, 0.0); assertEquals("m1", e.archiveUrl); assertEquals(7, e.importedAt)
        assertNull(game("u").toEntity("m1", 7)!!.blackAccuracy)
    }
}
