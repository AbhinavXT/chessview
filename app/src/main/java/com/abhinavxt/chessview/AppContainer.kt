package com.abhinavxt.chessview

import android.content.Context
import android.util.Log
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.abhinavxt.chessview.ui.viewmodel.OpeningReviewViewModel
import com.abhinavxt.chessview.data.GameRepository
import com.abhinavxt.chessview.data.PlayerRepository
import com.abhinavxt.chessview.data.analysis.AnalysisRunner
import com.abhinavxt.chessview.data.analysis.AnalysisService
import com.abhinavxt.chessview.data.analysis.OpeningBook
import com.abhinavxt.chessview.data.analysis.PuzzleRules
import com.abhinavxt.chessview.data.analysis.Reclassifier
import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.learn.FocusNotifier
import com.abhinavxt.chessview.data.learn.gamesToAutoAnalyse
import com.abhinavxt.chessview.data.learn.shouldNotify
import com.abhinavxt.chessview.data.insights.lossStreak
import com.abhinavxt.chessview.data.insights.toMyGames
import com.abhinavxt.chessview.data.learn.LessonBackfill
import com.abhinavxt.chessview.data.learn.LessonEvaluator
import androidx.room.withTransaction
import com.abhinavxt.chessview.data.puzzles.LichessImporter
import com.abhinavxt.chessview.data.puzzles.PuzzleGenerator
import com.abhinavxt.chessview.data.puzzles.PuzzleRating
import com.abhinavxt.chessview.data.puzzles.TacticsImport
import com.abhinavxt.chessview.data.chesscom.ChessComClient
import com.abhinavxt.chessview.data.database.AppDatabase
import com.abhinavxt.chessview.engine.NativeUciProcessFactory
import com.abhinavxt.chessview.engine.SearchLimits
import com.abhinavxt.chessview.engine.StockfishEngine
import com.abhinavxt.chessview.ui.theme.AppSettings
import com.abhinavxt.chessview.ui.theme.KeyValueStore
import com.abhinavxt.chessview.ui.viewmodel.AnalysisHost
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/** The permanent first player; other players are tracked in the `players` table. */
const val OWNER = "2im2im"

class AppContainer(context: Context) {
    // The binary ships as libstockfish.so so it is executable; the process starts on the first analyse.
    val engine by lazy {
        StockfishEngine(NativeUciProcessFactory(File(context.applicationInfo.nativeLibraryDir, "libstockfish.so")))
    }

    /** Loaded on first use; the first caller must be off the main thread. */
    val openingBook by lazy { OpeningBook.load { context.assets.open("openings.tsv") } }

    private val database = AppDatabase.create(context)
    val gameDao = database.gameDao()
    val lessonDao = database.lessonDao()
    val openingCardDao = database.openingCardDao()
    val woodpeckerDao = database.woodpeckerDao()
    val puzzleDao = database.puzzleDao()
    val lichessPuzzleDao = database.lichessPuzzleDao()
    private val chessCom = ChessComClient("ChessView/1 (personal Android app)")
    val gameRepository = GameRepository(chessCom, database.gameDao())

    /** Outlives every screen: analysis and the puzzle backfill carry on after the user leaves. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    val settings = AppSettings(object : KeyValueStore {
        override fun getString(key: String) = prefs.getString(key, null)
        override fun putString(key: String, value: String) { prefs.edit().putString(key, value).apply() }
        override fun getBoolean(key: String, default: Boolean) = prefs.getBoolean(key, default)
        override fun putBoolean(key: String, value: Boolean) { prefs.edit().putBoolean(key, value).apply() }
    })
    val playerRepository = PlayerRepository(
        OWNER, database.playerDao(), chessCom, prefs.getString("active_player", null),
        { prefs.edit().putString("active_player", it).apply() }, appScope,
    )

    /** Loads the bundled Lichess puzzles into Room once per process (a no-op when the asset version is already stored). */
    val tacticsImport by lazy {
        TacticsImport(
            LichessImporter(lichessPuzzleDao, { context.assets.open("lichess_puzzles.csv") }, { prefs.getString("tactics.setVersion", null) }, { prefs.edit().putString("tactics.setVersion", it).apply() }),
            appScope,
        )
    }

    fun loadPuzzleRating() = PuzzleRating(prefs.getFloat("tactics.rating", 1500f).toDouble(), prefs.getFloat("tactics.rd", 350f).toDouble())

    fun loadTacticsLastPlayed() = prefs.getLong("tactics.lastPlayed", 0L)

    fun saveTacticsLastPlayed(t: Long) { prefs.edit().putLong("tactics.lastPlayed", t).apply() }

    fun savePuzzleRating(r: PuzzleRating) { prefs.edit().putFloat("tactics.rating", r.r.toFloat()).putFloat("tactics.rd", r.rd.toFloat()).apply() }

    /** The Quick/Deep setting; applied to every analysis started without an explicit choice. */
    var deepAnalysis: Boolean
        get() = settings.deepAnalysis.value
        set(v) = settings.setDeepAnalysis(v)

    /** The "Engine lines" panel setting. */
    var showLines: Boolean
        get() = prefs.getBoolean("showLines", true)
        set(v) { prefs.edit().putBoolean("showLines", v).apply() }

    /** Top 3 lines for the position being viewed; waits its turn on the shared engine. */
    val engineLines: suspend (String, SearchLimits, ((List<com.abhinavxt.chessview.engine.EngineEval>) -> Unit)?) -> List<com.abhinavxt.chessview.engine.EngineEval> =
        { fen, limits, onUpdate -> engine.analyseLines(fen, 3, limits, onUpdate) }

    private fun defaultLimits() = if (deepAnalysis) SearchLimits.DEEP else SearchLimits.REVIEW

    val analysisRunner by lazy { AnalysisRunner(database.analysisDao(), engine::newGame, { fen, limits ->
        if (AnalysisRunner.LINES <= 1) engine.analyse(fen, limits)
        else engine.analyseLines(fen, AnalysisRunner.LINES, limits).let { it.first().copy(second = it.getOrNull(1)) }
    }, isBook = { openingBook.isBook(it) }) }

    val reclassifier by lazy {
        Reclassifier(database.analysisDao(), database.puzzleDao(), { openingBook.isBook(it) }, { block -> database.withTransaction { block() } }, { Log.i("Reclassifier", it) },
            onRelabel = { database.lessonDao().deleteResultsOfGame(it) },
        )
    }

    val lessonEvaluator by lazy {
        LessonEvaluator(
            database.lessonDao(), database.analysisDao()::plies, { playerRepository.players().first().map { it.lowercase() }.toSet() },
            { block -> database.withTransaction { block() } }, log = { Log.i("LessonEvaluator", it) },
            earlierGames = gameDao::gamesBetween,
        )
    }

    private val focusNotifier by lazy { FocusNotifier(context.applicationContext) }

    /** After an import added games: with a focus lesson active (and the switch on), analyse up to 5 new ones. */
    fun autoAnalyse(username: String, importStarted: Long) {
        appScope.launch {
            try {
                val games = gamesToAutoAnalyse(settings.autoAnalyse.value, database.lessonDao().focusOf(username), { since, n -> gameDao.unanalysedSince(username, since, importStarted, n) })
                // shortcut: a running batch is not joined; its games are skipped, not queued.
                if (games.isNotEmpty() && analysisHost.batch.value != null) Log.i("AutoAnalyse", "Batch already running; skipped ${games.size} new games")
                else if (games.isNotEmpty()) analysisHost.startBatch(games) // the batch skips a game that is already running manually
            } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.w("AutoAnalyse", "Failed", e) }
        }
    }

    /** After an import: auto-analyse, then remind the owner to rest after a losing run. */
    fun afterImport(username: String, importStarted: Long) {
        autoAnalyse(username, importStarted)
        if (!username.equals(OWNER, true)) return
        appScope.launch {
            try {
                val games = gameDao.recent(OWNER, 20).toMyGames(OWNER)
                val n = lossStreak(games, System.currentTimeMillis() / 1000, prefs.getLong("stoploss.lastNudged", 0L)) ?: return@launch
                if (focusNotifier.stopLoss(n)) prefs.edit().putLong("stoploss.lastNudged", games[n - 1].endTime).apply()
            } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.w("StopLoss", "Failed", e) }
        }
    }

    val lessonBackfill by lazy { LessonBackfill(database.lessonDao(), lessonEvaluator, { Log.i("LessonBackfill", it) }) }

    /** Relabel old games first, then fill in missing puzzles (the generator reads the new labels). */
    suspend fun backfillPuzzles(games: List<GameEntity>) {
        reclassifier.run()
        puzzleGenerator.backfill(games)
        try { lessonBackfill.run() } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.w("LessonBackfill", "Run failed", e) }
    }

    init {
        appScope.launch {
            try { reclassifier.run() } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.w("Reclassifier", "Startup run failed", e) }
            try { lessonBackfill.run() } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.w("LessonBackfill", "Startup run failed", e) }
        }
    }

    val analysisHost by lazy {
        AnalysisHost(database.analysisDao(), { g, limits ->
            analysisRunner.analyse(g, limits).onSuccess {
                // A generation failure is not an analysis failure; backfill retries it.
                try { puzzleGenerator.generate(g) } catch (e: CancellationException) { throw e } catch (e: Exception) {
                    Log.w("PuzzleGenerator", "Generation failed for game ${g.id}", e)
                }
                lessonEvaluator.afterAnalysis(g)?.takeIf { it.firstTime }?.let { o ->
                    val user = o.verdicts.firstOrNull()?.username ?: return@let
                    // Only games played since the focus was chosen; an old game analysed by hand stays quiet.
                    if (shouldNotify(g.endTime, database.lessonDao().focusOf(user), o.verdicts)) focusNotifier.notify(g, user, o.verdicts, o.newlyLearned)
                }
            }
        }, appScope, ::defaultLimits).also { h ->
            appScope.launch { h.notice.map { it != null }.distinctUntilChanged().collect { if (it) AnalysisService.start(context) } }
        }
    }

    /** Whether the notification permission prompt has been shown (it is asked once, at the first analysis). */
    var notificationAsked: Boolean
        get() = prefs.getBoolean("notifications.asked", false)
        set(v) { prefs.edit().putBoolean("notifications.asked", v).apply() }

    val openingReviewFactory by lazy {
        viewModelFactory { initializer { OpeningReviewViewModel(openingCardDao, gameDao, playerRepository.active) } }
    }

    val puzzleGenerator by lazy {
        PuzzleGenerator(
            database.analysisDao(), database.puzzleDao(), { playerRepository.players().first().toSet() },
            { engine.analyseLines(it, PuzzleRules.LINES) }, log = { Log.i("PuzzleGenerator", it) }, openingCards = openingCardDao,
        )
    }

    private val backfillClaimed = ConcurrentHashMap.newKeySet<String>()

    /** True once per process per player: the first caller runs that player's puzzle backfill. */
    fun claimBackfill(username: String) = backfillClaimed.add(username)

    private val autoImportDone = AtomicBoolean(false)

    /** True until an auto-import has completed in this process; a cancelled import does not count. */
    fun claimAutoImport() = !autoImportDone.get()

    fun autoImportCompleted() = autoImportDone.set(true)
}
