package com.abhinavxt.chessview

import android.content.Context
import com.abhinavxt.chessview.data.GameRepository
import com.abhinavxt.chessview.data.chesscom.ChessComClient
import com.abhinavxt.chessview.data.database.AppDatabase
import java.util.concurrent.atomic.AtomicBoolean

// shortcut: hardcoded single user, add a settings field when someone else uses the app
const val CHESS_COM_USERNAME = "2im2im"

class AppContainer(context: Context) {
    private val database = AppDatabase.create(context)
    val gameRepository = GameRepository(ChessComClient("ChessView/1 (personal Android app)"), database.gameDao())

    private val autoImportDone = AtomicBoolean(false)

    /** True until an auto-import has completed in this process; a cancelled import does not count. */
    fun claimAutoImport() = !autoImportDone.get()

    fun autoImportCompleted() = autoImportDone.set(true)
}
