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
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    private class Dao(var stored: List<GameEntity> = emptyList(), val signature: Flow<String> = flowOf("")) : GameDao {
        override fun observeGames(username: String): Flow<List<GameEntity>> =
            flowOf(stored.filter { it.whiteUsername.equals(username, true) || it.blackUsername.equals(username, true) })
        override suspend fun pgn(id: Long): String? = null
        override suspend fun explorerPage(username: String, white: Boolean, afterId: Long, limit: Int) = emptyList<com.abhinavxt.chessview.data.database.ExplorerRow>()
        override suspend fun gamesBetween(username: String, white: Boolean, afterTime: Long, afterId: Long, beforeTime: Long, beforeId: Long, limit: Int) = emptyList<com.abhinavxt.chessview.data.database.ExplorerRow>()
        override fun observeSignature(username: String): Flow<String> = signature
        override suspend fun unanalysed(username: String, limit: Int): List<GameEntity> = emptyList()
        override suspend fun unanalysedSince(username: String, since: Long, importedFrom: Long, limit: Int): List<GameEntity> = emptyList()
        override suspend fun recent(username: String, n: Int): List<GameEntity> = emptyList()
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

    @Test fun listRefreshesWhenSignatureChangesWithTheSameCount() = runTest(dispatcher) {
        val sig = kotlinx.coroutines.flow.MutableStateFlow("1:1")
        val dao = Dao(listOf(entity("u1", "me", "op")), sig)
        val vm = vm(Api(), dao)
        backgroundScope.launch { vm.games.collect {} }
        runCurrent()
        assertEquals(listOf("u1"), vm.games.value.map { it.url })
        dao.stored = listOf(entity("u2", "me", "op")) // delete u1 + insert u2: count unchanged, sum differs
        sig.value = "1:2"
        advanceUntilIdle()
        assertEquals(listOf("u2"), vm.games.value.map { it.url })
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

@OptIn(ExperimentalCoroutinesApi::class)
class EngineLinesViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
    private val afterE4 = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1"

    private class Fake(var gate: CompletableDeferred<Unit>? = null, val cp: Int = 30) {
        val calls = mutableListOf<String>()
        var cancelled = 0
        val limits = mutableListOf<com.abhinavxt.chessview.engine.SearchLimits>()
        var onUpdate: ((List<com.abhinavxt.chessview.engine.EngineEval>) -> Unit)? = null
        val fn: suspend (String, com.abhinavxt.chessview.engine.SearchLimits, ((List<com.abhinavxt.chessview.engine.EngineEval>) -> Unit)?) -> List<com.abhinavxt.chessview.engine.EngineEval> = { fen, lim, upd ->
            calls += fen; limits += lim; onUpdate = upd
            try { gate?.await() } catch (e: kotlinx.coroutines.CancellationException) { cancelled++; throw e }
            listOf(com.abhinavxt.chessview.engine.EngineEval(cp, null, "e2e4", listOf("e2e4", "e7e5"), 18))
        }
    }

    private fun vm(f: Fake, show: Boolean = true, host: AnalysisHost? = null, lines: suspend (String, com.abhinavxt.chessview.engine.SearchLimits, ((List<com.abhinavxt.chessview.engine.EngineEval>) -> Unit)?) -> List<com.abhinavxt.chessview.engine.EngineEval> = f.fn) = GamesViewModel(
        GameRepository(object : ChessComApi {
            override suspend fun archiveUrls(username: String) = emptyList<String>()
            override suspend fun monthGames(archiveUrl: String, etag: String?): Fetched<List<ChessComGame>> = Fetched.Fresh(emptyList(), null)
        }, object : GameDao {
            override fun observeGames(username: String): Flow<List<GameEntity>> = flowOf(emptyList())
            override suspend fun pgn(id: Long): String? = null
            override suspend fun explorerPage(username: String, white: Boolean, afterId: Long, limit: Int) = emptyList<com.abhinavxt.chessview.data.database.ExplorerRow>()
            override suspend fun gamesBetween(username: String, white: Boolean, afterTime: Long, afterId: Long, beforeTime: Long, beforeId: Long, limit: Int) = emptyList<com.abhinavxt.chessview.data.database.ExplorerRow>()
            override fun observeSignature(username: String): Flow<String> = flowOf("")
            override suspend fun unanalysed(username: String, limit: Int): List<GameEntity> = emptyList()
            override suspend fun unanalysedSince(username: String, since: Long, importedFrom: Long, limit: Int): List<GameEntity> = emptyList()
            override suspend fun recent(username: String, n: Int): List<GameEntity> = emptyList()
            override suspend fun archives(): List<ArchiveEntity> = emptyList()
            override suspend fun insertGames(games: List<GameEntity>): List<Long> = emptyList()
            override suspend fun upsertArchive(archive: ArchiveEntity) {}
        }),
        PlayerRepository("me", FakePlayerDao(), FakeChessCom(), "me", {}, CoroutineScope(dispatcher)),
        analysisHost = host, compute = dispatcher, lines = lines, initialShowLines = show,
    ) {}

    @Test fun rapidRequestsMakeOneCall() = runTest(dispatcher) {
        val f = Fake(); val vm = vm(f)
        vm.requestLines(start); vm.requestLines(afterE4); vm.requestLines(start)
        advanceUntilIdle()
        assertEquals(listOf(start), f.calls)
        assertTrue(vm.linesState.value is LinesUi.Ready)
    }

    @Test fun cacheHitMakesNoCall() = runTest(dispatcher) {
        val f = Fake(); val vm = vm(f)
        vm.requestLines(start); advanceUntilIdle()
        vm.requestLines(afterE4); advanceUntilIdle()
        vm.requestLines(start)
        assertTrue(vm.linesState.value is LinesUi.Ready)
        advanceUntilIdle()
        assertEquals(2, f.calls.size)
    }

    @Test fun newRequestCancelsRunningSearch() = runTest(dispatcher) {
        val f = Fake(CompletableDeferred()); val vm = vm(f)
        vm.requestLines(start); advanceTimeBy(LINES_DEBOUNCE_MS + 1); runCurrent()
        assertEquals(1, f.calls.size)
        vm.requestLines(afterE4); runCurrent()
        assertEquals(1, f.cancelled)
    }

    @Test fun blackToMoveEvalIsWhitePov() = runTest(dispatcher) {
        val f = Fake(cp = 120); val vm = vm(f)
        vm.requestLines(afterE4); advanceUntilIdle()
        val r = vm.linesState.value as LinesUi.Ready
        assertEquals("+1.2", r.lines.first().eval)
        assertEquals(18, r.depth)
    }

    @Test fun offMakesNoCallsAndTurningOnRequestsLast() = runTest(dispatcher) {
        val f = Fake(); val vm = vm(f, show = false)
        vm.requestLines(start); advanceUntilIdle()
        assertEquals(0, f.calls.size)
        assertEquals(LinesUi.Off, vm.linesState.value)
        vm.setShowLines(true); advanceUntilIdle()
        assertEquals(listOf(start), f.calls)
    }

    @Test fun initialStateIsIdleAndCancelResets() = runTest(dispatcher) {
        val f = Fake(CompletableDeferred()); val vm = vm(f)
        assertEquals(LinesUi.Idle, vm.linesState.value)
        vm.requestLines(start); advanceTimeBy(LINES_DEBOUNCE_MS + 1); runCurrent()
        vm.cancelLines(); runCurrent()
        assertEquals(1, f.cancelled)
        assertEquals(LinesUi.Idle, vm.linesState.value)
    }

    @Test fun mateAndStalemateSkipTheEngine() = runTest(dispatcher) {
        val f = Fake(); val vm = vm(f)
        vm.requestLines("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1"); advanceUntilIdle()
        assertEquals("Stalemate", (vm.linesState.value as LinesUi.Ready).note)
        vm.requestLines("R5k1/5ppp/8/8/8/8/8/6K1 b - - 0 1"); advanceUntilIdle()
        assertEquals("Checkmate", (vm.linesState.value as LinesUi.Ready).note)
        assertEquals(0, f.calls.size)
    }

    @Test fun crashShowsFriendlyErrorAndIsNotCached() = runTest(dispatcher) {
        var n = 0
        val ok = Fake()
        val vm = vm(Fake().let { ok }, lines = { fen, l, u -> if (n++ == 0) throw java.io.IOException("boom") else ok.fn(fen, l, u) })
        vm.requestLines(start); advanceUntilIdle()
        assertEquals(LinesUi.Error("Engine lines unavailable, try again"), vm.linesState.value)
        vm.requestLines(start); advanceUntilIdle()
        assertTrue(vm.linesState.value is LinesUi.Ready)
    }

    private fun ev(cp: Int, depth: Int) = com.abhinavxt.chessview.engine.EngineEval(cp, null, "e2e4", listOf("e2e4", "e7e5"), depth)

    @Test fun liveStreamsPartialsThenCachesOnlyFinal() = runTest(dispatcher) {
        val f = Fake(CompletableDeferred()); val vm = vm(f)
        vm.requestLines(start, live = true); advanceTimeBy(LINES_DEBOUNCE_MS + 1); runCurrent()
        assertEquals(com.abhinavxt.chessview.engine.SearchLimits.EXPLORE, f.limits.single())
        f.onUpdate!!(listOf(ev(30, 9))); runCurrent()
        val r = vm.linesState.value as LinesUi.Ready
        assertTrue(r.searching); assertEquals(9, r.depth); assertEquals(30, r.cp); assertEquals(listOf("e2e4", "e7e5"), r.lines.single().pv)
        assertNull(vm.scoreOf(start))
        f.gate!!.complete(Unit); advanceUntilIdle()
        assertFalse((vm.linesState.value as LinesUi.Ready).searching)
        assertEquals(30 to null, vm.scoreOf(start))
    }

    @Test fun nonLiveDoesNotStream() = runTest(dispatcher) {
        val f = Fake(); val vm = vm(f)
        vm.requestLines(start); advanceUntilIdle()
        assertNull(f.onUpdate)
    }

    @Test fun staleUpdateFromOldSearchIsIgnored() = runTest(dispatcher) {
        val f = Fake(CompletableDeferred()); val vm = vm(f)
        vm.requestLines(start, live = true); advanceTimeBy(LINES_DEBOUNCE_MS + 1); runCurrent()
        val old = f.onUpdate!!
        vm.requestLines(afterE4, live = true); runCurrent()
        assertEquals(1, f.cancelled)
        old(listOf(ev(99, 12))); runCurrent()
        assertTrue(vm.linesState.value is LinesUi.Loading)
    }

    @Test fun liveDoesNotWaitForAnalysisButNonLiveDoes() = runTest(dispatcher) {
        val dao = java.lang.reflect.Proxy.newProxyInstance(javaClass.classLoader, arrayOf(com.abhinavxt.chessview.data.database.AnalysisDao::class.java)) { _, _, _ -> null } as com.abhinavxt.chessview.data.database.AnalysisDao
        val host = AnalysisHost(dao, { _, _ -> Result.success(Unit) }, CoroutineScope(kotlinx.coroutines.Job()))
        host.running.value = setOf(7L)
        val f = Fake(); val vm = vm(f, host = host)
        vm.requestLines(start, gameId = 7L); advanceUntilIdle()
        assertEquals(0, f.calls.size)
        vm.requestLines(afterE4, gameId = 7L, live = true); advanceUntilIdle()
        assertEquals(listOf(afterE4), f.calls)
    }

    @Test fun deeperUsesFocusAndStopKeepsPartial() = runTest(dispatcher) {
        val f = Fake(); val vm = vm(f)
        vm.requestLines(start, live = true); advanceUntilIdle()
        f.gate = CompletableDeferred()
        vm.deeper(); runCurrent()
        assertEquals(com.abhinavxt.chessview.engine.SearchLimits.FOCUS, f.limits.last())
        assertTrue((vm.linesState.value as LinesUi.Ready).searching)
        f.onUpdate!!(listOf(ev(70, 24))); runCurrent()
        assertEquals(24, (vm.linesState.value as LinesUi.Ready).depth)
        vm.stopSearch(); runCurrent()
        val r = vm.linesState.value as LinesUi.Ready
        assertFalse(r.searching); assertEquals(24, r.depth)
        assertNull(vm.scoreOf(start)?.takeIf { it.first == 70 }) // partial is not cached
    }

    @Test fun deeperFinalReplacesCacheEntry() = runTest(dispatcher) {
        var cp = 30
        val vm = vm(Fake(), lines = { _, _, _ -> listOf(ev(cp, 18)) })
        vm.requestLines(start); advanceUntilIdle()
        assertEquals(30 to null, vm.scoreOf(start))
        cp = 45; vm.deeper(); advanceUntilIdle()
        assertEquals(45 to null, vm.scoreOf(start))
    }

    @Test fun lateUpdateAfterCacheHitRequestDoesNotOverwrite() = runTest(dispatcher) {
        val f = Fake(); val vm = vm(f)
        vm.requestLines(afterE4); advanceUntilIdle() // cache B
        f.gate = CompletableDeferred()
        vm.requestLines(start, live = true); advanceTimeBy(LINES_DEBOUNCE_MS + 1); runCurrent()
        val a = f.onUpdate!!
        vm.requestLines(afterE4); runCurrent() // cache hit for B
        a(listOf(ev(99, 12))); runCurrent()
        val r = vm.linesState.value as LinesUi.Ready
        assertFalse(r.searching); assertEquals(30, r.cp)
    }

    @Test fun stopBeforeFirstDepthLeavesLoading() = runTest(dispatcher) {
        val vm = vm(Fake(CompletableDeferred()))
        vm.requestLines(start); advanceTimeBy(LINES_DEBOUNCE_MS + 1); runCurrent()
        vm.deeper(); runCurrent()
        assertTrue(vm.linesState.value is LinesUi.Loading)
        vm.stopSearch(); runCurrent()
        assertTrue(vm.linesState.value is LinesUi.Error)
    }

    @Test fun deeperOnStalemateIsNoOp() = runTest(dispatcher) {
        val f = Fake(); val vm = vm(f)
        vm.requestLines("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1"); advanceUntilIdle()
        vm.deeper(); advanceUntilIdle()
        assertEquals(0, f.calls.size)
        assertEquals("Stalemate", (vm.linesState.value as LinesUi.Ready).note)
    }
}
