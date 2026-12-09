package com.abhinavxt.chessview

import android.content.Context
import com.abhinavxt.chessview.data.GameRepository
import com.abhinavxt.chessview.data.analysis.AnalysisRunner
import com.abhinavxt.chessview.data.chesscom.ChessComClient
import com.abhinavxt.chessview.data.database.AppDatabase
import com.abhinavxt.chessview.engine.NativeUciProcessFactory
import com.abhinavxt.chessview.engine.StockfishEngine
import com.abhinavxt.chessview.ui.viewmodel.AnalysisHost
import java.io.File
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
    val gameRepository = GameRepository(ChessComClient("ChessView/1 (personal Android app)"), database.gameDao())

    val analysisRunner by lazy { AnalysisRunner(database.analysisDao(), engine::newGame, { engine.analyse(it) }) }

    /** Outlives every screen so an analysis carries on after the user leaves the game. */
    val analysisHost by lazy {
        AnalysisHost(database.analysisDao(), { analysisRunner.analyse(it) }, CoroutineScope(SupervisorJob() + Dispatchers.Default))
    }

    private val autoImportDone = AtomicBoolean(false)

    /** True until an auto-import has completed in this process; a cancelled import does not count. */
    fun claimAutoImport() = !autoImportDone.get()

    fun autoImportCompleted() = autoImportDone.set(true)
}
