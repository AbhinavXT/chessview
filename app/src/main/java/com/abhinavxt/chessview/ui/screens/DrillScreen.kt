package com.abhinavxt.chessview.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.data.learn.DRILLS
import com.abhinavxt.chessview.data.learn.Drill
import com.abhinavxt.chessview.data.learn.DrillGoal
import com.abhinavxt.chessview.data.learn.DrillOutcome
import com.abhinavxt.chessview.data.learn.evalText
import com.abhinavxt.chessview.ui.components.BackTopBar
import com.abhinavxt.chessview.ui.theme.Spacing
import com.abhinavxt.chessview.ui.viewmodel.DrillViewModel

private fun Drill.goalText() = if (goal == DrillGoal.WIN) "Win" else "Draw"

@Composable
fun DrillListScreen(onDrill: (String) -> Unit, onBack: () -> Unit) {
    Scaffold(topBar = { BackTopBar("Endgame drills", onBack) }) { padding ->
        LazyColumn(Modifier.padding(padding), contentPadding = androidx.compose.foundation.layout.PaddingValues(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            item { Text("Play a standard endgame against the engine. Reach the goal before the move limit runs out.", style = MaterialTheme.typography.bodyMedium) }
            items(DRILLS, key = { it.id }) { d ->
                Box2(d.title) {
                    Text("${d.goalText()} · within ${d.maxPlies / 2} moves", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(d.text, style = MaterialTheme.typography.bodyMedium)
                    Button({ onDrill(d.id) }) { Text("Play") }
                }
            }
        }
    }
}

@Composable
fun DrillScreen(vm: DrillViewModel, id: String, onBack: () -> Unit) {
    LaunchedEffect(id) { vm.open(id) }
    val activity = LocalContext.current as? android.app.Activity
    DisposableEffect(Unit) { onDispose { if (activity?.isChangingConfigurations != true) vm.leave() } }
    val s by vm.state.collectAsStateWithLifecycle()
    val st = s?.takeIf { it.drill.id == id }
    Scaffold(topBar = { BackTopBar(st?.drill?.title ?: "Endgame drill", onBack) }) { padding ->
        if (st == null) return@Scaffold
        val d = st.drill
        SessionBoard(
            fen = st.fen, flipped = !st.myWhite, highlight = st.last,
            inputEnabled = !st.busy && st.outcome == null && st.feedback == null && !st.error,
            onMove = vm::move, modifier = Modifier.padding(padding),
        ) {
            Text("${d.goalText()} within ${d.maxPlies / 2} moves. Moves played: ${st.plies / 2}", style = MaterialTheme.typography.titleMedium)
            Text(d.text, style = MaterialTheme.typography.bodyMedium)
            when {
                st.error -> {
                    Text("The engine did not answer.", color = MaterialTheme.colorScheme.error)
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        Button(vm::retryEngine) { Text("Retry") }
                        OutlinedButton(vm::restart) { Text("Restart") }
                    }
                }
                st.outcome != null -> {
                    Text(
                        when (st.outcome) {
                            DrillOutcome.GOAL -> "Goal reached."
                            DrillOutcome.LIMIT -> "Out of moves. The goal was not reached in time."
                            else -> if (d.goal == DrillGoal.WIN) "Not this time: the win is gone." else "Not this time: the draw is lost."
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        Button(vm::restart) { Text("Play again") }
                        OutlinedButton(onBack) { Text("Back") }
                    }
                }
                st.feedback != null -> {
                    Text(st.feedback, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        Button(vm::tryAgain) { Text("Try again") }
                        OutlinedButton(vm::showBest) { Text("Show best") }
                    }
                }
                st.busy -> Text("Engine is thinking…", style = MaterialTheme.typography.bodyMedium)
                else -> Text(
                    "Your move" + (st.eval?.let { " · engine: ${evalText(it, st.myWhite)}" } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
