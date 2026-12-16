package com.abhinavxt.chessview.data

import com.abhinavxt.chessview.data.chesscom.ChessComApi
import com.abhinavxt.chessview.data.chesscom.ChessComGame
import com.abhinavxt.chessview.data.chesscom.ChessComHttpException
import com.abhinavxt.chessview.data.chesscom.Fetched
import com.abhinavxt.chessview.data.database.PlayerDao
import com.abhinavxt.chessview.data.database.PlayerEntity
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class FakePlayerDao(vararg names: String) : PlayerDao {
    val rows = MutableStateFlow(names.mapIndexed { i, n -> PlayerEntity(n, i.toLong()) })
    var removedKeep: List<String>? = null
    var onDelete: () -> Unit = {}
    val focusDeleted = mutableListOf<String>()
    override fun observeAll() = rows
    override suspend fun insert(player: PlayerEntity): Long =
        if (rows.value.any { it.username == player.username }) -1 else { rows.value += player; 1 }
    override suspend fun isTracked(u: String) = rows.value.any { it.username == u }
    override suspend fun deletePlayer(u: String) { rows.value = rows.value.filter { it.username != u } }
    override suspend fun deletePuzzlesOf(u: String) {}
    override suspend fun deleteGamesNotIn(u: String, keep: List<String>) { onDelete(); removedKeep = keep }
    override suspend fun deletePuzzlesOfGamesNotIn(u: String, keep: List<String>) {}
    override suspend fun deleteArchivesOf(u: String) {}
    override suspend fun deleteFocusOf(u: String) { focusDeleted += u }
}

class FakeChessCom(val failure: Exception? = null) : ChessComApi {
    val asked = mutableListOf<String>()
    override suspend fun archiveUrls(username: String): List<String> { asked += username; failure?.let { throw it }; return emptyList() }
    override suspend fun monthGames(archiveUrl: String, etag: String?): Fetched<List<ChessComGame>> = TODO()
}

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerRepositoryTest {
    private val prefs = MutableStateFlow<String?>(null)

    private fun TestScope.repo(dao: FakePlayerDao = FakePlayerDao(), api: ChessComApi = FakeChessCom(), stored: String? = null) =
        PlayerRepository("2im2im", dao, api, stored, { prefs.value = it }, CoroutineScope(UnconfinedTestDispatcher(testScheduler)))

    private suspend fun PlayerRepository.addError(name: String): String =
        try { add(name); fail("expected PlayerException"); "" } catch (e: PlayerException) { e.message!! }

    @Test fun addNormalisesChecksTheApiAndSaves() = runTest {
        val api = FakeChessCom(); val dao = FakePlayerDao()
        assertEquals("hikaru", repo(dao, api).add("  Hikaru "))
        assertEquals(listOf("hikaru"), api.asked)
        assertEquals(listOf("hikaru"), dao.rows.value.map { it.username })
    }

    @Test fun invalidNamesNeverReachTheApi() = runTest {
        val api = FakeChessCom(); val r = repo(api = api)
        for (n in listOf("ab", "a/b", "../x", "a b", "x".repeat(26))) r.addError(n)
        assertTrue(api.asked.isEmpty())
    }

    @Test fun notFoundAndClosedAndRateLimited() = runTest {
        assertEquals(NOT_FOUND_MESSAGE, repo(api = FakeChessCom(ChessComHttpException(404, "u"))).addError("ghost"))
        assertEquals(NOT_FOUND_MESSAGE, repo(api = FakeChessCom(ChessComHttpException(410, "u"))).addError("ghost"))
        assertEquals(RATE_LIMIT_MESSAGE, repo(api = FakeChessCom(ChessComHttpException(429, "u"))).addError("ghost"))
        val dao = FakePlayerDao()
        repo(dao, FakeChessCom(IOException("offline"))).addError("ghost")
        assertTrue(dao.rows.value.isEmpty()) // nothing saved on any failure
    }

    @Test fun duplicatesAreRejectedInAnyCase() = runTest {
        val r = repo(FakePlayerDao("hikaru"))
        assertEquals("Already in your list.", r.addError("HIKARU"))
        assertEquals("Already in your list.", r.addError("2IM2IM")) // the owner
    }

    @Test fun playersListsOwnerFirst() = runTest {
        assertEquals(listOf("2im2im", "a", "b"), repo(FakePlayerDao("a", "b")).players().first())
    }

    @Test fun storedActiveThatIsNotTrackedFallsBackToOwner() = runTest {
        assertEquals("2im2im", repo(stored = "gone").active.value)
        assertEquals("2im2im", prefs.value)
        assertEquals("hikaru", repo(FakePlayerDao("hikaru"), stored = "Hikaru").active.value)
    }

    @Test fun selectingAJustAddedPlayerSticks() = runTest {
        val r = repo(); r.select(r.add("hikaru"))
        assertEquals("hikaru", r.active.value)
        assertEquals("hikaru", prefs.value)
    }

    @Test fun selectIgnoresUntrackedNames() = runTest {
        val r = repo(FakePlayerDao("a"))
        r.select("ghost")
        assertEquals("2im2im", r.active.value)
        r.select("A")
        assertEquals("a", r.active.value)
        r.select("2IM2IM")
        assertEquals("2im2im", r.active.value)
    }

    @Test fun removeSwitchesActiveToOwnerAndKeepsOthers() = runTest {
        val dao = FakePlayerDao("a", "b"); val r = repo(dao, stored = "a")
        r.remove("A")
        assertEquals("2im2im", r.active.value)
        assertEquals(listOf("b"), dao.rows.value.map { it.username })
        assertEquals(listOf("2im2im", "b"), dao.removedKeep)
        assertEquals(listOf("a"), dao.focusDeleted)
    }

    @Test fun ownerCannotBeRemoved() = runTest {
        val dao = FakePlayerDao("a"); repo(dao).remove("2im2im")
        assertEquals(null, dao.removedKeep)
        assertEquals(emptyList<String>(), dao.focusDeleted)
    }
}
