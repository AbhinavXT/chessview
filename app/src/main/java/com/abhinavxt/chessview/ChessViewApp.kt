package com.abhinavxt.chessview

import android.app.Application

class ChessViewApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
