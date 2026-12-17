package com.abhinavxt.chessview.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.chess.sqIndex
import com.abhinavxt.chessview.chess.sqName
import com.abhinavxt.chessview.ui.components.BackTopBar
import com.abhinavxt.chessview.ui.components.ChessBoard
import com.abhinavxt.chessview.ui.components.EmptyState
import com.abhinavxt.chessview.ui.theme.Spacing
import com.abhinavxt.chessview.ui.theme.results
import com.abhinavxt.chessview.ui.viewmodel.THREAT_SESSION_SIZE
import com.abhinavxt.chessview.ui.viewmodel.ThreatDrillViewModel

private val THREAT_ARROW = Color(0xFFBA1A1A)

@Composable
fun ThreatDrillScreen(vm: ThreatDrillViewModel, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.start() }
    val item = ui.item
    Scaffold(topBar = { BackTopBar(if (item != null && !ui.done) "Blunder check ${ui.index + 1} of ${ui.items.size}" else "Blunder check", onBack) }) { padding ->
        val m = Modifier.padding(padding)
        when {
            ui.loading -> Box(m.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            item == null -> EmptyState(
                "Nothing to check yet", "Analyse some games, or let the tactics puzzles finish loading, then come back.", m, "Back" to onBack,
            )
            ui.done -> Column(m.fillMaxSize().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                PanelCard {
                    Text("Session complete", style = MaterialTheme.typography.titleLarge)
                    Text("${ui.score} of ${ui.items.size} threats spotted", style = MaterialTheme.typography.headlineSmall)
                    Text("Before every move, ask what your opponent's last move threatens.", style = MaterialTheme.typography.bodyMedium)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    Button({ vm.start(again = true) }) { Text("Another $THREAT_SESSION_SIZE") }
                    OutlinedButton(onBack) { Text("Done") }
                }
            }
            else -> {
                val revealed = ui.tapped != null
                val board: @Composable (Modifier) -> Unit = { b ->
                    ChessBoard(
                        fen = item.fen, flipped = item.flipped, modifier = b,
                        selected = ui.tapped?.let(::sqIndex),
                        marks = if (revealed) item.answer.mapTo(HashSet(), ::sqIndex) else emptySet(),
                        onSquareTap = if (revealed) null else { i -> vm.tap(sqName(i)) },
                        arrows = if (revealed) listOf(item.move to THREAT_ARROW) else emptyList(),
                    )
                }
                val panel: @Composable () -> Unit = {
                    PanelCard {
                        Text(item.prompt, style = MaterialTheme.typography.titleSmall)
                        if (revealed) {
                            if (ui.correct == true) Text("Spotted it", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.results.win)
                            else Text("Missed it", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                            Text(item.reveal, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (revealed) Button(vm::next) { Text(if (ui.index + 1 >= ui.items.size) "Finish" else "Next") }
                }
                BoxWithConstraints(m.fillMaxSize()) {
                    if (maxWidth > maxHeight) {
                        val side = (maxHeight - Spacing.l * 2).coerceIn(120.dp, maxWidth / 2)
                        Row(Modifier.fillMaxSize().padding(Spacing.l), horizontalArrangement = Arrangement.spacedBy(Spacing.l)) {
                            board(Modifier.size(side))
                            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.m)) { panel() }
                        }
                    } else {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                            Box(Modifier.fillMaxWidth(), Alignment.Center) { board(Modifier) }
                            panel()
                        }
                    }
                }
            }
        }
    }
}
