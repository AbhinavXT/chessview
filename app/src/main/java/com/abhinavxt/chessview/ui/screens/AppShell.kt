package com.abhinavxt.chessview.ui.screens

import com.abhinavxt.chessview.ui.viewmodel.TacticsMode
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.abhinavxt.chessview.R
import com.abhinavxt.chessview.ui.theme.AppSettings
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.ui.components.PlayerMenu
import com.abhinavxt.chessview.ui.viewmodel.DrillViewModel
import com.abhinavxt.chessview.ui.viewmodel.GamesViewModel
import com.abhinavxt.chessview.ui.viewmodel.LearnViewModel
import com.abhinavxt.chessview.ui.viewmodel.OpeningExplorerViewModel
import com.abhinavxt.chessview.ui.viewmodel.OpeningReviewViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.abhinavxt.chessview.ChessViewApp
import com.abhinavxt.chessview.ui.viewmodel.ImportUiState
import com.abhinavxt.chessview.ui.viewmodel.PuzzlesViewModel
import com.abhinavxt.chessview.ui.viewmodel.ThreatDrillViewModel
import com.abhinavxt.chessview.ui.viewmodel.TacticsViewModel
import kotlinx.coroutines.launch

private enum class PlayerDialog { None, Add, Manage }

@Composable
fun AppShell(vm: GamesViewModel, puzzles: PuzzlesViewModel, tactics: TacticsViewModel, explorer: OpeningExplorerViewModel, learn: LearnViewModel, drills: DrillViewModel, threat: ThreatDrillViewModel, settings: AppSettings, openRequest: Route.Game? = null, onOpened: () -> Unit = {}, openTab: Tab? = null, onTabOpened: () -> Unit = {}) {
    val nav = rememberNavState()
    LaunchedEffect(openTab) { if (openTab != null) { nav.select(openTab); onTabOpened() } }
    LaunchedEffect(openRequest) { if (openRequest != null) { if (nav.current is Route.Game) nav.back(); nav.push(openRequest); onOpened() } }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val holder = rememberSaveableStateHolder()
    val state by vm.importState.collectAsStateWithLifecycle()
    val active by vm.activePlayer.collectAsStateWithLifecycle()
    val playerList by vm.playerList.collectAsStateWithLifecycle()
    val addState by vm.addState.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf(PlayerDialog.None) }
    val playerMenu: @Composable RowScope.() -> Unit = {
        PlayerMenu(
            active, playerList, vm.owner, vm::selectPlayer,
            onAdd = { vm.resetAdd(); dialog = PlayerDialog.Add },
            onManage = { dialog = PlayerDialog.Manage },
        )
        IconButton(onClick = { nav.push(Route.Settings) }) { Icon(painterResource(R.drawable.ic_settings), contentDescription = "Settings") }
    }
    when (dialog) {
        PlayerDialog.Add -> AddPlayerDialog(addState, vm::addPlayer, onDismiss = { dialog = PlayerDialog.None; vm.resetAdd() })
        PlayerDialog.Manage -> ManagePlayersDialog(playerList, vm.owner, vm::requestRemove, onDismiss = { dialog = PlayerDialog.None })
        PlayerDialog.None -> {}
    }

    val opening: OpeningReviewViewModel = viewModel(factory = (LocalContext.current.applicationContext as ChessViewApp).container.openingReviewFactory)
    val openingDue by opening.dueCount.collectAsStateWithLifecycle()
    val inOpening = nav.current is Route.OpeningReview
    LaunchedEffect(nav.tab, nav.current == null) { opening.refresh() } // "due" is relative to now
    LaunchedEffect(inOpening) { if (!inOpening) opening.end() } // leaving the session discards it
    val inTactics = nav.current is Route.TacticsSession
    LaunchedEffect(inTactics) { if (!inTactics) tactics.end() } // leaving the session discards it

    BackHandler(enabled = nav.stack.isNotEmpty() || nav.tab != Tab.Games) { nav.back() }

    LaunchedEffect(state) {
        val msg = when (val s = state) {
            is ImportUiState.Done -> if (s.newGames == 0) "No new games on chess.com" else "${s.newGames} new ${if (s.newGames == 1) "game" else "games"}"
            is ImportUiState.Failed -> s.message
            else -> return@LaunchedEffect
        }
        // clear state first (no re-show on rotation); show in scope, since the state change cancels this effect
        vm.messageShown()
        scope.launch { snackbar.showSnackbar(msg) }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbar, if (nav.current == null) Modifier else Modifier.navigationBarsPadding()) },
        bottomBar = {
            if (nav.current == null) {
                NavigationBar {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = nav.tab == t,
                            onClick = { nav.select(t) },
                            icon = { Icon(painterResource(t.icon), contentDescription = null) },
                            label = { Text(t.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        // One horizontal inset (cutout, nav bar) for every screen, so top bars and content line up.
        Box(Modifier.padding(padding).consumeWindowInsets(padding).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            val openGame = { url: String -> nav.push(Route.Game(url)) }
            val openGameAt = { url: String, ply: Int -> nav.push(Route.Game(url, ply)) }
            val openGameAtPly = { url: String, ply: Int? -> nav.push(Route.Game(url, ply)) }
            when (val r = nav.current) {
                is Route.Lesson -> LessonScreen(learn, r.id, openGameAtPly, onTheme = { nav.push(Route.TacticsSession(it)) }, onExplorer = { nav.push(Route.OpeningExplorer) }, onDrill = { nav.push(Route.Drill(it)) }, onBack = { nav.back() })
                Route.Drills -> DrillListScreen(onDrill = { nav.push(Route.Drill(it)) }, onBack = { nav.back() })
                is Route.Drill -> DrillScreen(drills, r.id, onBack = { nav.back() })
                Route.ThreatDrill -> ThreatDrillScreen(threat, onBack = { nav.back() })
                is Route.Game -> androidx.compose.runtime.key(r) { GameDetailScreen(vm, settings, r.url, r.ply, onBack = { nav.back() }) }
                Route.OpeningReview -> OpeningReviewScreen(opening, openGameAt, onBack = { nav.back() })
                Route.PuzzleSession -> PuzzleSessionScreen(puzzles, openGameAt, onBack = { nav.back() })
                is Route.TacticsSession -> {
                    val context = LocalContext.current
                    TacticsSessionScreen(tactics, r.theme, r.mode, r.blind, onOpenLichess = { id ->
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://lichess.org/training/$id")))
                    }, onBack = { nav.back() })
                }
                Route.Settings -> SettingsScreen(settings, onBack = { nav.back() })
                Route.Themes -> ThemesScreen(tactics, onPick = { nav.push(Route.TacticsSession(it)) }, onBack = { nav.back() })
                Route.OpeningExplorer -> {
                    val insights by vm.insights.collectAsStateWithLifecycle()
                    OpeningExplorerScreen(explorer, insights?.games, openGame, onBack = { nav.back() })
                }
                is Route.OpeningGames -> OpeningGamesScreen(vm, r.family, r.side, openGame, onBack = { nav.back() })
                null -> holder.SaveableStateProvider(nav.tab.name) {
                    when (nav.tab) {
                        Tab.Games -> GamesScreen(vm, playerMenu, openGame)
                        Tab.Stats -> StatsScreen(vm, playerMenu, openGame)
                        Tab.Puzzles -> PuzzlesScreen(puzzles, tactics, active, playerMenu, onStartSession = { nav.push(Route.PuzzleSession) }, onTactics = { nav.push(Route.TacticsSession(null)) }, onReviewTactics = { nav.push(Route.TacticsSession(null, TacticsMode.REVIEW)) }, onBlindfold = { nav.push(Route.TacticsSession(null, blind = true)) }, onWoodpecker = { nav.push(Route.TacticsSession(null, TacticsMode.WOODPECKER)) }, onThemes = { nav.push(Route.Themes) }, onTrainTheme = { nav.push(Route.TacticsSession(it)) }, onBlunderCheck = { nav.push(Route.ThreatDrill) }, openingDue = openingDue, onReviewOpenings = { nav.push(Route.OpeningReview) })
                        Tab.Learn -> LearnScreen(learn, playerMenu, openGameAtPly, onLesson = { nav.push(Route.Lesson(it)) }, onExplorer = { nav.push(Route.OpeningExplorer) }, onTactics = { nav.push(Route.TacticsSession(null)) }, onThemes = { nav.push(Route.Themes) }, onDrills = { nav.push(Route.Drills) })
                        Tab.Openings -> OpeningsScreen(vm, playerMenu, onExplore = { nav.push(Route.OpeningExplorer) }, onOpenOpening = { family, side -> nav.push(Route.OpeningGames(family, side)) }, openingDue = openingDue, onReview = { nav.push(Route.OpeningReview) })
                    }
                }
            }
        }
    }
}
