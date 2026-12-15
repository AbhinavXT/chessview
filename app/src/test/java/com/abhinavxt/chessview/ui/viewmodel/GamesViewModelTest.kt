package com.abhinavxt.chessview.ui.viewmodel

import com.abhinavxt.chessview.data.FakeChessCom
import com.abhinavxt.chessview.data.FakePlayerDao
import com.abhinavxt.chessview.data.GameRepository
import com.abhinavxt.chessview.data.NOT_FOUND_MESSAGE
import com.abhinavxt.chessview.data.PlayerRepository
import com.abhinavxt.chessview.data.RATE_LIMIT_MESSAGE
import com.abhinavxt.chessview.data.chesscom.ChessComHttpException
import kotlinx.coroutines.CoroutineScope
import com.abhinavxt.chessview.data.chesscom.ChessComApi
import com.abhinavxt.chessview.data.chesscom.ChessComGame
import com.abhinavxt.chessview.data.chesscom.ChessComPlayer
import com.abhinavxt.chessview.data.chesscom.Fetched
import com.abhinavxt.chessview.data.database.ArchiveEntity
import com.abhinavxt.chessview.data.database.GameDao
import com.abhinavxt.chessview.data.database.GameEntity
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GamesViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private class Api(val gate: CompletableDeferred<Unit>? = null, val fail: Boolean = false, val failure: IOException? = null, val games: List<ChessComGame> = emptyList()) : ChessComApi {
        var calls = 0
        val asked = mutableListOf<String>()
        override suspend fun archiveUrls(username: String): List<String> {
            calls++
            asked += username
            failure?.let { throw it }
            gate?.await()
            if (fail) throw IOException("offline")
            return if (games.isEmpty()) emptyList() else listOf("m")
        }
        override suspend fun monthGames(archiveUrl: String, etag: String?): Fetched<List<ChessComGame>> = Fetched.Fresh(games, null)
    }

    private class Dao(val stored: List<GameEntity> = emptyList()) : GameDao {
        override fun observeGames(username: String): Flow<List<GameEntity>> =
            flowOf(stored.filter { it.whiteUsername.equals(username, true) || it.blackUsername.equals(username, true) })
        override fun observeCount(): Flow<Int> = flowOf(0)
        override suspend fun unanalysed(username: String, limit: Int): List<GameEntity> = emptyList()
        override suspend fun archives(): List<ArchiveEntity> = emptyList()
        override suspend fun insertGames(games: List<GameEntity>): List<Long> = games.map { 1L }
        override suspend fun upsertArchive(archive: ArchiveEntity) {}
    }

    private fun players(active: String = "me", vararg others: String) =
        PlayerRepository("me", FakePlayerDao(*others), FakeChessCom(), active, {}, CoroutineScope(dispatcher))

    private fun vm(api: Api, dao: Dao = Dao(), players: PlayerRepository = players()) =
        GamesViewModel(GameRepository(api, dao), players, compute = dispatcher) {}

    private fun cgame(url: String) = ChessComGame(
        url = url, pgn = "1. e4", endTime = 1, timeClass = "rapid", timeControl = "600", fen = "f",
        white = ChessComPlayer("me", 1500, "win"), black = ChessComPlayer("op", 1400, "resigned"),
    )


    @Test fun runningThenDone() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val vm = vm(Api(gate))
        vm.import()
        assertTrue(vm.importState.value is ImportUiState.Running)
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        assertEquals(ImportUiState.Done(0), vm.importState.value)
    }

    @Test fun secondImportWhileRunningIsIgnored() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val api = Api(gate)
        val vm = vm(api)
        vm.import()
        runCurrent()
        vm.import()
        gate.complete(Unit)
        runCurrent()
        assertEquals(1, api.calls)
    }

    @Test fun manualImportUpgradesRunningQuietImport() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val api = Api(gate)
        val vm = vm(api)
        vm.import(quiet = true)
        runCurrent()
        vm.import()
        gate.complete(Unit)
        runCurrent()
        assertEquals(1, api.calls)
        assertEquals(ImportUiState.Done(0), vm.importState.value)
    }

    @Test fun onCompleteRunsOnlyWhenImportFinishes() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        var done = 0
        val vm = vm(Api(gate))
        vm.import(quiet = true) { done++ }
        runCurrent()
        assertEquals(0, done)
        gate.complete(Unit)
        runCurrent()
        assertEquals(1, done)
        val failing = vm(Api(fail = true))
        failing.import(quiet = true) { done++ }
        runCurrent()
        assertEquals(2, done)
    }

    @Test fun failureCarriesFriendlyMessage() = runTest(dispatcher) {
        val vm = vm(Api(fail = true))
        vm.import()
        runCurrent()
        assertEquals(ImportUiState.Failed(FAILURE_MESSAGE), vm.importState.value)
    }

    @Test fun messageShownResetsToIdle() = runTest(dispatcher) {
        val vm = vm(Api())
        vm.import()
        runCurrent()
        vm.messageShown()
        assertEquals(ImportUiState.Idle, vm.importState.value)
    }

    @Test fun quietFailureEndsIdle() = runTest(dispatcher) {
        val vm = vm(Api(fail = true))
        vm.import(quiet = true)
        runCurrent()
        assertEquals(ImportUiState.Idle, vm.importState.value)
    }

    @Test fun quietZeroNewGamesEndsIdle() = runTest(dispatcher) {
        val vm = vm(Api())
        vm.import(quiet = true)
        runCurrent()
        assertEquals(ImportUiState.Idle, vm.importState.value)
    }

    @Test fun quietWithNewGamesReportsDone() = runTest(dispatcher) {
        val vm = vm(Api(games = listOf(cgame("a"), cgame("b"))))
        vm.import(quiet = true)
        runCurrent()
        assertEquals(ImportUiState.Done(2), vm.importState.value)
    }

    @Test fun insightsAndFilteredGamesComeFromTheDao() = runTest(dispatcher) {
        val e = com.abhinavxt.chessview.data.database.GameEntity(
            url = "u1", pgn = "1. e4", endTime = 1, timeClass = "rapid", timeControl = "600", rules = "chess", rated = true,
            initialFen = "i", finalFen = "f", whiteUsername = "me", whiteRating = 1500, whiteResult = "win",
            blackUsername = "op", blackRating = 1400, blackResult = "resigned", whiteAccuracy = null, blackAccuracy = null,
            archiveUrl = "m", importedAt = 0,
        )
        val vm = vm(Api(), Dao(listOf(e)))
        backgroundScope.launch { vm.insights.collect {} }
        backgroundScope.launch { vm.filteredGames.collect {} }
        assertEquals(null, vm.insights.value)
        runCurrent()
        assertEquals(1, vm.insights.value?.games?.size)
        assertEquals("u1", vm.game("u1")?.url)
        assertEquals(1, vm.filteredGames.value?.size)
        vm.setFilter(com.abhinavxt.chessview.data.insights.GameFilter(query = "zzz"))
        runCurrent()
        assertEquals(0, vm.filteredGames.value?.size)
    }

    private fun entity(url: String, white: String, black: String) = com.abhinavxt.chessview.data.database.GameEntity(
        url = url, pgn = "1. e4", endTime = 1, timeClass = "rapid", timeControl = "600", rules = "chess", rated = true,
        initialFen = "i", finalFen = "f", whiteUsername = white, whiteRating = 1500, whiteResult = "win",
        blackUsername = black, blackRating = 1400, blackResult = "resigned", whiteAccuracy = null, blackAccuracy = null,
        archiveUrl = "m", importedAt = 0,
    )

    @Test fun switchingPlayerReinsightsFromTheirSideAndResetsFilter() = runTest(dispatcher) {
        val p = players("me", "op")
        val vm = vm(Api(), Dao(listOf(entity("g1", "me", "op"))), p)
        backgroundScope.launch { vm.insights.collect {} }
        runCurrent()
        assertEquals(com.abhinavxt.chessview.data.insights.Side.White, vm.game("g1")?.side)
        vm.setFilter(com.abhinavxt.chessview.data.insights.GameFilter(query = "zzz"))
        p.select("op")
        runCurrent()
        assertEquals(com.abhinavxt.chessview.data.insights.Side.Black, vm.game("g1")?.side)
        assertEquals(com.abhinavxt.chessview.data.insights.GameFilter(), vm.filter.value)
    }

    @Test fun importTargetsTheActivePlayer() = runTest(dispatcher) {
        val api = Api(); val p = players("me", "op")
        val vm = vm(api, players = p)
        runCurrent()
        p.select("op")
        vm.import()
        runCurrent()
        assertEquals(listOf("op"), api.asked)
    }

    @Test fun switchingCancelsTheRunningImport() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>(); val p = players("me", "op")
        val vm = vm(Api(gate), players = p)
        runCurrent()
        vm.import()
        runCurrent()
        p.select("op")
        runCurrent()
        assertEquals(ImportUiState.Idle, vm.importState.value)
        gate.complete(Unit)
        runCurrent()
        assertEquals(ImportUiState.Idle, vm.importState.value)
    }

    @Test fun importAfterSwitchDuringOwnersImportRunsForTheNewPlayer() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>(); val api = Api(gate); val p = players("me", "op")
        val vm = vm(api, players = p)
        runCurrent()
        vm.import(quiet = true)
        runCurrent()
        p.select("op")
        vm.import()
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf("me", "op"), api.asked)
        assertEquals(ImportUiState.Done(0), vm.importState.value)
    }

    @Test fun removePlayerStopsAndJoinsItsImportBeforeDeleting() = runTest(dispatcher) {
        val events = mutableListOf<String>()
        val gate = object : ChessComApi {
            override suspend fun archiveUrls(username: String): List<String> {
                try { CompletableDeferred<Unit>().await() } finally {
                    withContext(NonCancellable) { yield(); events += "import stopped" }
                }
                return emptyList()
            }
            override suspend fun monthGames(archiveUrl: String, etag: String?): Fetched<List<ChessComGame>> = Fetched.Fresh(emptyList(), null)
        }
        val pd = FakePlayerDao("op"); pd.onDelete = { events += "rows deleted" }
        val p = PlayerRepository("me", pd, FakeChessCom(), "op", {}, CoroutineScope(dispatcher))
        val vm = GamesViewModel(GameRepository(gate, Dao()), p, compute = dispatcher) {}
        runCurrent()
        vm.import()
        runCurrent()
        vm.removePlayer("OP")
        runCurrent()
        assertEquals(listOf("import stopped", "rows deleted"), events)
        assertEquals(ImportUiState.Idle, vm.importState.value)
    }

    @Test fun cancelImportGoesIdle() = runTest(dispatcher) {
        val vm = vm(Api(CompletableDeferred()))
        vm.import(); runCurrent()
        vm.cancelImport(); runCurrent()
        assertEquals(ImportUiState.Idle, vm.importState.value)
    }

    @Test fun httpErrorsMapToMessages() = runTest(dispatcher) {
        for ((code, msg) in listOf(404 to NOT_FOUND_MESSAGE, 410 to NOT_FOUND_MESSAGE, 429 to RATE_LIMIT_MESSAGE, 500 to FAILURE_MESSAGE)) {
            val vm = vm(Api(failure = ChessComHttpException(code, "u")))
            vm.import(); runCurrent()
            assertEquals(ImportUiState.Failed(msg), vm.importState.value)
        }
    }

    @Test fun addPlayerSelectsAndImportsTheNewPlayer() = runTest(dispatcher) {
        val api = Api()
        val vm = vm(api)
        backgroundScope.launch { vm.playerList.collect {} }
        runCurrent()
        vm.addPlayer("  Opp "); runCurrent()
        assertEquals(AddState.Done, vm.addState.value)
        assertEquals(listOf("me", "opp"), vm.playerList.value)
        assertEquals("opp", vm.activePlayer.value)
        assertTrue(vm.importState.value.let { it is ImportUiState.Running && it.username == "opp" || it is ImportUiState.Done })
        assertEquals(listOf("opp"), api.asked) // the import; the name check went to the player repository's own api
    }

    @Test fun addPlayerFailureShowsTheMessageAndChangesNothing() = runTest(dispatcher) {
        val p = PlayerRepository("me", FakePlayerDao(), FakeChessCom(ChessComHttpException(404, "opp")), "me", {}, CoroutineScope(dispatcher))
        val vm = GamesViewModel(GameRepository(Api(), Dao()), p, compute = dispatcher) {}
        vm.addPlayer("opp"); runCurrent()
        assertEquals(AddState.Error(NOT_FOUND_MESSAGE), vm.addState.value)
        assertEquals("me", vm.activePlayer.value)
        assertEquals(ImportUiState.Idle, vm.importState.value)
    }

    @Test fun blankAddIsIgnored() = runTest(dispatcher) {
        val api = Api()
        val vm = vm(api)
        runCurrent()
        vm.addPlayer(""); vm.addPlayer("   "); runCurrent()
        assertEquals(AddState.Idle, vm.addState.value)
        assertEquals(emptyList<String>(), api.asked)
        assertEquals(listOf("me"), vm.playerList.value)
    }

    @Test fun addContinuesWhenTheDialogIsDismissed() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val slow = object : ChessComApi by FakeChessCom() {
            override suspend fun archiveUrls(username: String): List<String> { gate.await(); return emptyList() }
        }
        val p = PlayerRepository("me", FakePlayerDao(), slow, "me", {}, CoroutineScope(dispatcher))
        val vm = vm(Api(), players = p)
        runCurrent()
        vm.addPlayer("opp"); runCurrent()
        vm.resetAdd() // dialog closed while busy: must not cancel or clear
        assertEquals(AddState.Busy, vm.addState.value)
        gate.complete(Unit); runCurrent()
        assertEquals(AddState.Done, vm.addState.value)
        assertEquals("opp", vm.activePlayer.value)
    }

    @Test fun requestRemoveDeletesThePlayerAndFallsBackToOwner() = runTest(dispatcher) {
        val vm = vm(Api(), players = players("opp", "opp"))
        runCurrent()
        vm.requestRemove("opp"); runCurrent()
        assertEquals("me", vm.activePlayer.value)
    }
}
