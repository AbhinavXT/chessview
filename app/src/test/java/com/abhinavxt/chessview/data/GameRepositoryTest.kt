package com.abhinavxt.chessview.data

import com.abhinavxt.chessview.data.chesscom.Accuracies
import com.abhinavxt.chessview.data.chesscom.ChessComApi
import com.abhinavxt.chessview.data.chesscom.ChessComGame
import com.abhinavxt.chessview.data.chesscom.ChessComHttpException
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

private fun game(url: String, pgn: String? = "1. e4", acc: Accuracies? = null, rules: String = "chess", setup: String? = null) = ChessComGame(
    url = url, pgn = pgn, endTime = 1, timeClass = "rapid", timeControl = "600", fen = "f", rules = rules, initialSetup = setup,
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

private class FakeDao(val failSave: Exception? = null) : GameDao {
    val games = linkedMapOf<String, GameEntity>()
    val archives = mutableMapOf<String, ArchiveEntity>()
    override fun observeGames(username: String): Flow<List<GameEntity>> = flowOf(games.values.toList())
    override suspend fun pgn(id: Long): String? = null
    override suspend fun explorerPage(username: String, white: Boolean, afterId: Long, limit: Int) = emptyList<com.abhinavxt.chessview.data.database.ExplorerRow>()
    override suspend fun gamesBetween(username: String, white: Boolean, afterTime: Long, afterId: Long, beforeTime: Long, beforeId: Long, limit: Int) = emptyList<com.abhinavxt.chessview.data.database.ExplorerRow>()
    override fun observeSignature(username: String): Flow<String> = flowOf(games.size.toString())
    override suspend fun unanalysed(username: String, limit: Int): List<GameEntity> = emptyList()
    override suspend fun unanalysedSince(username: String, since: Long, importedFrom: Long, limit: Int): List<GameEntity> = emptyList()
    override suspend fun recent(username: String, n: Int): List<GameEntity> = emptyList()
    override suspend fun archives() = archives.values.toList()
    override suspend fun saveMonth(archive: ArchiveEntity, games: List<GameEntity>): Int {
        failSave?.let { throw it }
        return super.saveMonth(archive, games)
    }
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

    @Test fun monthHttpErrorPropagatesAndKeepsEarlierMonths() = runTest {
        val dao = FakeDao()
        val api = FakeApi(months, failOn = "m2", failure = ChessComHttpException(429, "m2"))
        try { GameRepository(api, dao).importGames("me"); fail() } catch (e: ChessComHttpException) { assertEquals(429, e.code) }
        assertEquals(setOf("a", "b"), dao.games.keys)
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
        try { GameRepository(api, FakeDao()).importGames("me"); fail() }
        catch (e: IOException) { assertTrue(e.cause is kotlinx.serialization.SerializationException) }
    }

    @Test fun nonIoFailureIsWrappedAsIOException() = runTest {
        val dao = FakeDao(failSave = IllegalStateException("disk full"))
        try { GameRepository(FakeApi(months), dao).importGames("me"); fail() }
        catch (e: IOException) { assertTrue(e.cause is IllegalStateException) }
    }

    @Test fun notModifiedMonthIsUntouched() = runTest {
        val dao = FakeDao(); var now = 100L
        val repo = GameRepository(FakeApi(months), dao, clock = { now })
        repo.importGames("me")
        val before = dao.archives.toMap()
        now = 200
        repo.importGames("me")
        assertEquals(before, dao.archives)
        assertEquals(100L, dao.archives["m1"]!!.fetchedAt)
    }

    @Test fun progressIsReportedOncePerMonth() = runTest {
        val seen = mutableListOf<ImportProgress>()
        GameRepository(FakeApi(months), FakeDao()).importGames("me") { seen += it }
        assertEquals(listOf(ImportProgress(1, 2, 2), ImportProgress(2, 2, 3)), seen)
    }

    @Test fun nonChessGameWithoutSetupIsSkipped() = runTest {
        val api = FakeApi(mapOf("m1" to listOf(game("a", rules = "chess960"), game("b", rules = "chess960", setup = "x"), game("c"))))
        assertEquals(2, GameRepository(api, FakeDao()).importGames("me"))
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

    @Test fun unknownOrClosedAccountThrowsCodeAndSavesNothing() = runTest {
        for (code in listOf(404, 410)) {
            val dao = FakeDao()
            val api = object : ChessComApi {
                override suspend fun archiveUrls(username: String): List<String> = throw ChessComHttpException(code, "u")
                override suspend fun monthGames(archiveUrl: String, etag: String?) = Fetched.NotModified
            }
            try { GameRepository(api, dao).importGames("ghost"); fail() } catch (e: ChessComHttpException) { assertEquals(code, e.code) }
            assertTrue(dao.games.isEmpty() && dao.archives.isEmpty())
        }
    }

    @Test fun usernameIsNormalisedBeforeTheApiCall() = runTest {
        val seen = mutableListOf<String>()
        val api = object : ChessComApi {
            override suspend fun archiveUrls(username: String): List<String> { seen += username; return emptyList() }
            override suspend fun monthGames(archiveUrl: String, etag: String?) = Fetched.NotModified
        }
        val repo = GameRepository(api, FakeDao())
        repo.importGames("  Hikaru ")
        assertEquals(listOf("hikaru"), seen)
    }
}
