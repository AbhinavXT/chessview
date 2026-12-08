package com.abhinavxt.chessview

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.abhinavxt.chessview.ui.screens.GamesScreen
import com.abhinavxt.chessview.ui.theme.ChessviewTheme
import com.abhinavxt.chessview.ui.viewmodel.GamesViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: GamesViewModel by viewModels {
        viewModelFactory {
            initializer { GamesViewModel((application as ChessViewApp).container.gameRepository, CHESS_COM_USERNAME) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ChessviewTheme { GamesScreen(viewModel, CHESS_COM_USERNAME) }
        }
    }
}
