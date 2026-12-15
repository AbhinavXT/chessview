package com.abhinavxt.chessview

import android.content.Context
import android.util.Log
import com.abhinavxt.chessview.data.GameRepository
import com.abhinavxt.chessview.data.analysis.AnalysisRunner
import com.abhinavxt.chessview.data.analysis.PuzzleRules
import com.abhinavxt.chessview.data.puzzles.PuzzleGenerator
import com.abhinavxt.chessview.data.chesscom.ChessComClient
import com.abhinavxt.chessview.data.database.AppDatabase
import com.abhinavxt.chessview.engine.NativeUciProcessFactory
import com.abhinavxt.chessview.engine.StockfishEngine
import com.abhinavxt.chessview.ui.viewmodel.AnalysisHost
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.util.concurrent.atomic.AtomicBoolean

// shortcut: hardcoded single user, add a settings field when someone else uses the app
const val CHESS_COM_USERNAME = "2im2im"

class AppContainer(context: Context) {
    // The binary ships as libstockfish.so so it is executable; the process starts on the first analyse.
    val engine by lazy {
        StockfishEngine(NativeUciProcessFactory(File(context.applicationInfo.nativeLibraryDir, "libstockfish.so")))
    }

    private val database = AppDatabase.create(context)
    val gameDao = database.gameDao()
    val puzzleDao = database.puzzleDao()
    val gameRepository = GameRepository(ChessComClient("ChessView/1 (personal Android app)"), database.gameDao())

    val analysisRunner by lazy { AnalysisRunner(database.analysisDao(), engine::newGame, { engine.analyse(it) }) }

    /** Outlives every screen: analysis and the puzzle backfill carry on after the user leaves. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val analysisHost by lazy {
        AnalysisHost(database.analysisDao(), { g ->
            analysisRunner.analyse(g).onSuccess {
                // A generation failure is not an analysis failure; backfill retries it.
                try { puzzleGenerator.generate(g) } catch (e: CancellationException) { throw e } catch (e: Exception) {
                    Log.w("PuzzleGenerator", "Generation failed for game ${g.id}", e)
                }
            }
        }, appScope)
    }

    val puzzleGenerator by lazy {
        PuzzleGenerator(
            database.analysisDao(), database.puzzleDao(), CHESS_COM_USERNAME,
            { engine.analyseLines(it, PuzzleRules.LINES) }, log = { Log.i("PuzzleGenerator", it) },
        )
    }

    private val backfillClaimed = AtomicBoolean(false)

    /** True once per process: the first caller runs the puzzle backfill. */
    fun claimBackfill() = backfillClaimed.compareAndSet(false, true)

    private val autoImportDone = AtomicBoolean(false)

    /** True until an auto-import has completed in this process; a cancelled import does not count. */
    fun claimAutoImport() = !autoImportDone.get()

    fun autoImportCompleted() = autoImportDone.set(true)
}
