package com.abhinavxt.chessview

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
        setContent { ChessviewTheme { AppShell(viewModel, puzzlesViewModel, tacticsViewModel, explorerViewModel) } }
    }
}
