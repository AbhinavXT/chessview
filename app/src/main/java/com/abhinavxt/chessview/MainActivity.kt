package com.abhinavxt.chessview

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import android.graphics.Color
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.ui.theme.Appearance
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.abhinavxt.chessview.ui.screens.AppShell
import com.abhinavxt.chessview.ui.theme.ChessviewTheme
import com.abhinavxt.chessview.ui.viewmodel.GamesViewModel
import com.abhinavxt.chessview.ui.viewmodel.OpeningExplorerViewModel
import com.abhinavxt.chessview.ui.viewmodel.PuzzlesViewModel
import com.abhinavxt.chessview.ui.viewmodel.TacticsViewModel

class MainActivity : ComponentActivity() {
    private val container get() = (application as ChessViewApp).container
    private val viewModel: GamesViewModel by viewModels {
        viewModelFactory { initializer { GamesViewModel(container.gameRepository, container.playerRepository, container.analysisHost,
            lines = container.engineLines, initialShowLines = container.showLines, saveShowLines = { container.showLines = it }) } }
    }

    private val puzzlesViewModel: PuzzlesViewModel by viewModels {
        viewModelFactory {
            initializer {
                PuzzlesViewModel(
                    container.puzzleDao, container.gameDao, container.playerRepository.active, container.analysisHost, container.puzzleGenerator::backfill,
                    container::claimBackfill, container.appScope,
                )
            }
        }
    }

    private val tacticsViewModel: TacticsViewModel by viewModels {
        viewModelFactory {
            initializer {
                TacticsViewModel(container.lichessPuzzleDao, container.tacticsImport.state, container.tacticsImport::start, container::loadPuzzleRating, container::savePuzzleRating,
                    loadLastPlayed = container::loadTacticsLastPlayed, saveLastPlayed = container::saveTacticsLastPlayed)
            }
        }
    }

    private val explorerViewModel: OpeningExplorerViewModel by viewModels {
        viewModelFactory { initializer { OpeningExplorerViewModel(container.gameRepository, container.playerRepository.active) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (container.claimAutoImport()) viewModel.import(quiet = true, onComplete = container::autoImportCompleted)
        setContent {
            val settings = container.settings
            val choice by settings.theme.collectAsStateWithLifecycle()
            val appearance by settings.appearance.collectAsStateWithLifecycle()
            val dark = when (appearance) { Appearance.System -> isSystemInDarkTheme(); Appearance.Light -> false; Appearance.Dark -> true }
            // Bar icon colours follow the app's own mode, not the system's.
            SideEffect {
                enableEdgeToEdge(
                    SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                )
            }
            ChessviewTheme(dark, choice) { AppShell(viewModel, puzzlesViewModel, tacticsViewModel, explorerViewModel, settings) }
        }
    }
}
