package com.abhinavxt.chessview

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.mutableStateOf
import com.abhinavxt.chessview.data.learn.FocusNotifier
import com.abhinavxt.chessview.ui.screens.Route
import com.abhinavxt.chessview.ui.screens.Tab
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import android.graphics.Color
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.ui.theme.Appearance
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.abhinavxt.chessview.ui.screens.AppShell
import com.abhinavxt.chessview.ui.theme.ChessviewTheme
import com.abhinavxt.chessview.ui.viewmodel.DrillViewModel
import com.abhinavxt.chessview.ui.viewmodel.GamesViewModel
import com.abhinavxt.chessview.ui.viewmodel.LearnViewModel
import com.abhinavxt.chessview.ui.viewmodel.OpeningExplorerViewModel
import com.abhinavxt.chessview.ui.viewmodel.PuzzlesViewModel
import com.abhinavxt.chessview.ui.viewmodel.TacticsViewModel
import com.abhinavxt.chessview.ui.viewmodel.ThreatDrillViewModel

class MainActivity : ComponentActivity() {
    private val container get() = (application as ChessViewApp).container
    private val viewModel: GamesViewModel by viewModels {
        viewModelFactory { initializer { GamesViewModel(container.gameRepository, container.playerRepository, container.analysisHost,
            lines = container.engineLines, initialShowLines = container.showLines, saveShowLines = { container.showLines = it }, openingBook = { container.openingBook }, lessonDao = container.lessonDao, onImported = container::afterImport) } }
    }

    private val puzzlesViewModel: PuzzlesViewModel by viewModels {
        viewModelFactory {
            initializer {
                PuzzlesViewModel(
                    container.puzzleDao, container.gameDao, container.playerRepository.active, container.analysisHost, container::backfillPuzzles,
                    container::claimBackfill, container.appScope,
                )
            }
        }
    }

    private val tacticsViewModel: TacticsViewModel by viewModels {
        viewModelFactory {
            initializer {
                TacticsViewModel(container.lichessPuzzleDao, container.tacticsImport.state, container.tacticsImport::start, container::loadPuzzleRating, container::savePuzzleRating,
                    loadLastPlayed = container::loadTacticsLastPlayed, saveLastPlayed = container::saveTacticsLastPlayed,
                    boost = { puzzlesViewModel.boosts() }, woodpeckerDao = container.woodpeckerDao)
            }
        }
    }

    private val explorerViewModel: OpeningExplorerViewModel by viewModels {
        viewModelFactory { initializer { OpeningExplorerViewModel(container.gameRepository, container.playerRepository.active) } }
    }

    private val learnViewModel: LearnViewModel by viewModels {
        viewModelFactory { initializer { LearnViewModel(container.lessonDao, container.playerRepository.active, onFocusActivated = ::requestNotifications) } }
    }

    private val drillViewModel: DrillViewModel by viewModels {
        viewModelFactory { initializer { DrillViewModel(container.engineLines) } }
    }

    private val threatDrillViewModel: ThreatDrillViewModel by viewModels {
        viewModelFactory { initializer { ThreatDrillViewModel(container.puzzleDao, container.lichessPuzzleDao, container.playerRepository.active, { container.loadPuzzleRating().display }) } }
    }

    /** The review a tapped focus notification asks for; AppShell opens it and clears it. */
    private val openRequest = mutableStateOf<Route.Game?>(null)

    /** The tab a tapped break reminder asks for; AppShell selects it and clears it. */
    private val openTab = mutableStateOf<Tab?>(null)

    private fun readIntent(i: Intent?) {
        if (i == null || i.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return // a recents relaunch replays old extras
        if (i.getBooleanExtra(FocusNotifier.EXTRA_STATS, false)) { openTab.value = Tab.Stats; i.removeExtra(FocusNotifier.EXTRA_STATS) }
        val url = i.getStringExtra(FocusNotifier.EXTRA_URL) ?: return
        openRequest.value = Route.Game(url, i.getIntExtra(FocusNotifier.EXTRA_PLY, -1).takeIf { it >= 0 })
        i.removeExtra(FocusNotifier.EXTRA_URL)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) readIntent(intent)
        enableEdgeToEdge()
        if (container.claimAutoImport()) viewModel.import(quiet = true, onComplete = container::autoImportCompleted)
        askNotificationsOnFirstAnalysis()
        setContent {
            val settings = container.settings
            val choice by settings.theme.collectAsStateWithLifecycle()
            val appearance by settings.appearance.collectAsStateWithLifecycle()
            val dark = when (appearance) { Appearance.System -> isSystemInDarkTheme(); Appearance.Light -> false; Appearance.Dark -> true }
            // Bar icon colours follow the app's own mode, not the system's.
            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                )
            }
            ChessviewTheme(dark, choice) { AppShell(viewModel, puzzlesViewModel, tacticsViewModel, explorerViewModel, learnViewModel, drillViewModel, threatDrillViewModel, settings, openRequest.value, { openRequest.value = null }, openTab.value) { openTab.value = null } }
        }
    }

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /** Asked once, when the first analysis starts; denial only hides the notification, the analysis still runs. */
    private fun askNotificationsOnFirstAnalysis() {
        if (Build.VERSION.SDK_INT < 33) return
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                if (container.notificationAsked) return@repeatOnLifecycle
                container.analysisHost.notice.first { it != null }
                container.notificationAsked = true
                requestNotifications()
            }
        }
    }

    /** Shared by the first analysis and activating a focus lesson. */
    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT < 33) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
