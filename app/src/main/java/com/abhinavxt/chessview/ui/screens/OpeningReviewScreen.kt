package com.abhinavxt.chessview.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.ui.components.BackTopBar
import com.abhinavxt.chessview.ui.components.EmptyState
import com.abhinavxt.chessview.ui.theme.Spacing
import com.abhinavxt.chessview.ui.theme.results
import com.abhinavxt.chessview.ui.viewmodel.OPhase
import com.abhinavxt.chessview.ui.viewmodel.OpeningReviewViewModel

@Composable
fun OpeningReviewScreen(vm: OpeningReviewViewModel, onOpenGame: (url: String, ply: Int) -> Unit, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.ensureStarted() }
    val title = if (ui.total > 0 && ui.phase != OPhase.DONE) "Opening ${ui.index + 1} of ${ui.total}" else "Opening review"
    Scaffold(topBar = { BackTopBar(title, onBack) }) { padding ->
        when {
            ui.phase == OPhase.IDLE || (ui.phase == OPhase.LEAD_IN && ui.fen.isEmpty()) -> Text("Loading…", Modifier.padding(padding).padding(Spacing.l))
            ui.phase == OPhase.DONE && ui.total == 0 -> EmptyState("Nothing due", "Opening slips from your analysed games show up here.", Modifier.padding(padding), "Back" to onBack)
            ui.phase == OPhase.DONE -> Column(Modifier.padding(padding).fillMaxSize().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                PanelCard {
                    Text("Session complete", style = MaterialTheme.typography.titleLarge)
                    Text("${ui.solved} / ${ui.total} solved first try", style = MaterialTheme.typography.headlineSmall)
                }
                Button(onBack) { Text("Done") }
            }
            else -> SessionBoard(
                fen = ui.fen, flipped = ui.flipped, highlight = ui.highlight,
                inputEnabled = ui.phase == OPhase.ASK, onMove = vm::submit, modifier = Modifier.padding(padding),
            ) {
                PanelCard {
                    Text(if (ui.flipped) "Black to move" else "White to move", style = MaterialTheme.typography.titleSmall)
                    Text(if (ui.phase == OPhase.LEAD_IN) "Replaying your game…" else ui.prompt, style = MaterialTheme.typography.bodyLarge)
                    ui.message?.let {
                        val colour = when (ui.phase) {
                            OPhase.CORRECT -> MaterialTheme.results.win
                            OPhase.WRONG -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                        Text(it, style = MaterialTheme.typography.titleMedium, color = colour)
                    }
                    if (ui.phase == OPhase.ASK) Text("Tap a piece, then a square.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    when (ui.phase) {
                        OPhase.ASK -> OutlinedButton(vm::showSolution) { Text("Show solution") }
                        OPhase.WRONG -> {
                            Button(vm::tryAgain) { Text("Try again") }
                            OutlinedButton(vm::showSolution) { Text("Show solution") }
                        }
                        OPhase.CORRECT, OPhase.SHOWN -> {
                            Button(vm::next) { Text(if (ui.index == ui.total - 1) "Finish" else "Next") }
                            val url = ui.gameUrl
                            val ply = ui.gamePly
                            if (url != null && ply != null) OutlinedButton({ onOpenGame(url, ply) }) { Text("Open game") }
                        }
                        else -> {}
                    }
                }
            }
        }
    }
}
