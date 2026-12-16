package com.abhinavxt.chessview.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.chess.START_FEN
import com.abhinavxt.chessview.chess.replay
import com.abhinavxt.chessview.data.insights.MyGame
import com.abhinavxt.chessview.data.insights.Side
import com.abhinavxt.chessview.data.insights.drillOver
import com.abhinavxt.chessview.data.insights.moveText
import com.abhinavxt.chessview.ui.components.BackTopBar
import com.abhinavxt.chessview.ui.components.ChessBoard
import com.abhinavxt.chessview.ui.components.EmptyState
import com.abhinavxt.chessview.ui.components.GameCard
import com.abhinavxt.chessview.ui.components.WdlBar
import com.abhinavxt.chessview.ui.theme.Spacing
import com.abhinavxt.chessview.ui.theme.results
import com.abhinavxt.chessview.ui.viewmodel.OpeningExplorerViewModel

private const val GAME_LIST_CAP = 50

@Composable
fun OpeningExplorerScreen(vm: OpeningExplorerViewModel, games: List<MyGame>?, onOpenGame: (String) -> Unit, onBack: () -> Unit) {
    val side by vm.side.collectAsStateWithLifecycle()
    val path by vm.path.collectAsStateWithLifecycle()
    val tree by vm.tree.collectAsStateWithLifecycle()
    var showGames by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showGames || path.isNotEmpty()) { if (showGames) showGames = false else vm.up() }
    val drill by vm.drill.collectAsStateWithLifecycle()
    drill?.let { d ->
        BackHandler { vm.exitDrill() }
        DrillScreen(d, flipped = side == Side.Black, vm)
        return
    }
    val t = tree
    val node = remember(t, path) { t?.node(path) }
    val ids = remember(node) { node?.gameIds.orEmpty().take(GAME_LIST_CAP) }

    Scaffold(topBar = { BackTopBar(if (showGames) "Games reaching this position" else "Explore your moves", { if (showGames) showGames = false else onBack() }) }) { p ->
        if (showGames) {
            val byId = remember(games) { games?.associateBy { it.entity.id }.orEmpty() }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(Spacing.l, p.calculateTopPadding() + Spacing.s, Spacing.l, p.calculateBottomPadding() + Spacing.l),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                val shownGames = ids.mapNotNull { byId[it] }
                item(key = "label") {
                    val total = node?.wdl?.total ?: 0
                    Text(
                        when {
                            games == null -> "Loading games..."
                            shownGames.isEmpty() -> "No games to show"
                            total > ids.size -> "Newest ${ids.size} of $total"
                            else -> "$total games"
                        },
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                items(shownGames, key = { it.url }) { g -> GameCard(g, onClick = { onOpenGame(g.url) }) }
            }
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(top = p.calculateTopPadding())) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.s)) {
                Side.entries.forEachIndexed { i, s ->
                    SegmentedButton(
                        selected = side == s, onClick = { vm.setSide(s) },
                        shape = SegmentedButtonDefaults.itemShape(i, Side.entries.size),
                    ) { Text("As ${s.name}") }
                }
            }
            when {
                t == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                t.node(emptyList())!!.wdl.total == 0 -> EmptyState("No games", "No standard games as ${side.name} yet.")
                else -> {
                    val fen = remember(path) { if (path.isEmpty()) START_FEN else replay(START_FEN, path).last().fenAfter }
                    val kids = remember(t, path) { t.children(path) }
                    LazyColumn(contentPadding = PaddingValues(bottom = p.calculateBottomPadding() + Spacing.l)) {
                        item(key = "board") {
                            Column(Modifier.padding(horizontal = Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                                ChessBoard(fen, flipped = side == Side.Black, Modifier.align(Alignment.CenterHorizontally))
                                Text(moveText(path).ifEmpty { "Start position" }, style = MaterialTheme.typography.titleMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                                    OutlinedButton(onClick = vm::up, enabled = path.isNotEmpty()) { Text("Back") }
                                    OutlinedButton(onClick = vm::reset, enabled = path.isNotEmpty()) { Text("Start") }
                                    OutlinedButton(onClick = vm::startDrill, enabled = !drillOver(t, path)) { Text("Drill") }
                                }
                            }
                        }
                        item(key = "games") {
                            val n = node?.wdl?.total ?: 0
                            TextButton(onClick = { showGames = true }, enabled = n > 0, modifier = Modifier.padding(horizontal = Spacing.s)) {
                                Text("Games reaching this position ($n)")
                            }
                            HorizontalDivider()
                        }
                        if (path.size >= t.maxPlies) {
                            item { Text("Explorer stops at ${t.maxPlies} plies", Modifier.padding(Spacing.l), style = MaterialTheme.typography.bodyMedium) }
                        } else if (kids.isEmpty()) {
                            item { Text("No games continue from here", Modifier.padding(Spacing.l), style = MaterialTheme.typography.bodyMedium) }
                        }
                        items(kids, key = { it.first }) { (san, n) ->
                            Row(
                                Modifier.fillMaxWidth().clickable(role = Role.Button) { vm.play(san) }.padding(horizontal = Spacing.l, vertical = Spacing.m),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.m),
                            ) {
                                Text(san, Modifier.width(64.dp), style = MaterialTheme.typography.titleMedium)
                                Text("${n.wdl.total}", Modifier.width(40.dp), style = MaterialTheme.typography.bodyMedium)
                                WdlBar(n.wdl, Modifier.weight(1f), showLabels = false)
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrillScreen(d: OpeningExplorerViewModel.Drill, flipped: Boolean, vm: OpeningExplorerViewModel) {
    val fen = remember(d.path) { d.fen }
    val myTurn = !d.over && (d.path.size % 2 == 0) == !flipped
    Scaffold(topBar = { BackTopBar("Drill your repertoire", { vm.exitDrill() }) }) { p ->
        SessionBoard(
            fen = fen, flipped = flipped, highlight = null,
            inputEnabled = myTurn,
            onMove = vm::drillMove,
            modifier = Modifier.padding(top = p.calculateTopPadding()),
        ) {
            PanelCard {
                Text(moveText(d.path).ifEmpty { "Start position" }, style = MaterialTheme.typography.titleMedium)
                d.feedback?.let {
                    Text(it.text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium, color = if (it.good) MaterialTheme.results.win else MaterialTheme.colorScheme.error)
                    it.hint?.let { h -> Text(h, style = MaterialTheme.typography.bodyMedium) }
                }
                if (d.over) {
                    Text(if (d.answered == 0) "No moves to drill from here" else "${d.correct} of ${d.answered} correct", style = MaterialTheme.typography.titleMedium)
                } else if (!myTurn) {
                    Text("Opponent is thinking\u2026", style = MaterialTheme.typography.bodyMedium)
                } else if (d.triedHere) {
                    Text("Try another move, or tap Show.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text("Play your usual move.", style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (d.over) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    Button(vm::restartDrill) { Text("Again") }
                    OutlinedButton({ vm.exitDrill(toStart = true) }) { Text("Done") }
                }
            } else if (myTurn && d.triedHere) {
                OutlinedButton(vm::drillShow) { Text("Show") }
            }
        }
    }
}
