package com.abhinavxt.chessview.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.material3.CircularProgressIndicator
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.data.database.PuzzleStats
import com.abhinavxt.chessview.ui.components.EmptyState
import com.abhinavxt.chessview.ui.components.plural
import com.abhinavxt.chessview.ui.theme.Numeric
import com.abhinavxt.chessview.ui.theme.Spacing
import com.abhinavxt.chessview.ui.viewmodel.BatchProgress
import com.abhinavxt.chessview.ui.viewmodel.PuzzlesViewModel
import kotlin.math.ceil
import kotlin.math.roundToInt

private fun minutes(games: Int) = ceil(games * 1.5).toInt() // rough: 1-2 min per game on the emulator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PuzzlesScreen(vm: PuzzlesViewModel, player: String, playerMenu: @Composable RowScope.() -> Unit, onStartSession: () -> Unit) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val batch by vm.batch.collectAsStateWithLifecycle()
    val pending by vm.pending.collectAsStateWithLifecycle()
    val newPuzzles by vm.newPuzzles.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.onTabShown() }

    Scaffold(topBar = { TopAppBar(title = { Text("Puzzles", style = MaterialTheme.typography.titleLarge) }, actions = playerMenu) }) { padding ->
        val s = stats
        if (s == null) {
            Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        if (s.total == 0 && batch == null) {
            EmptyState(
                "No puzzles for $player yet",
                if (pending > 0) "Analyse some of your games and your mistakes become puzzles. Keep the app open while it runs."
                else "Your analysed games have no puzzle-worthy mistakes yet. Import more games to analyse.",
                Modifier.padding(padding),
                if (pending > 0) batchLabel(pending) to vm::startBatch else null,
            )
            return@Scaffold
        }
        LazyColumn(
            Modifier.padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            if (s.total > 0) {
                item { StatsCard(s) }
                item { StartCard(s, onStart = { vm.startSession(false, onStartSession) }, onPractise = { vm.startSession(true, onStartSession) }) }
            }
            item { BatchCard(batch, pending, newPuzzles, vm::startBatch, vm::cancelBatch) }
        }
    }
}

private fun batchLabel(n: Int) = "Analyse next $n games (~${minutes(n)} min)"

@Composable
private fun StatsCard(s: PuzzleStats) {
    CardBox {
        Text("Your puzzles", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat("${s.total}", "total")
            Stat("${s.due}", "due now")
            Stat("${s.solved}", "solved")
            Stat("${s.failed}", "missed")
        }
        Text("Your first answer counts, so a retry still shows as missed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val tried = s.solved + s.failed
        if (tried > 0) Text("Success rate ${(100.0 * s.solved / tried).roundToInt()}%", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column {
        Text(value, style = MaterialTheme.typography.headlineSmall.merge(Numeric))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StartCard(s: PuzzleStats, onStart: () -> Unit, onPractise: () -> Unit) {
    CardBox {
        if (s.due > 0) {
            Button(onStart, Modifier.fillMaxWidth()) { Text("Start (${s.due} due)") }
        } else {
            Text("All caught up", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onPractise, Modifier.fillMaxWidth()) { Text("Practise anyway") }
        }
    }
}

@Composable
private fun BatchCard(batch: BatchProgress?, pending: Int, newPuzzles: Int?, onStart: () -> Unit, onCancel: () -> Unit) {
    CardBox {
        Text("Find more puzzles", style = MaterialTheme.typography.titleMedium)
        if (batch != null && !batch.finished) {
            LinearProgressIndicator(progress = { if (batch.total == 0) 0f else batch.done / batch.total.toFloat() }, Modifier.fillMaxWidth())
            Text("Game ${(batch.done + 1).coerceAtMost(batch.total)} of ${batch.total}", style = MaterialTheme.typography.bodyMedium.merge(Numeric))
            Text("Keep the app open.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onCancel) { Text("Cancel") }
        } else {
            if (batch?.finished == true && newPuzzles != null) Text(plural(newPuzzles, "new puzzle"), style = MaterialTheme.typography.bodyMedium)
            if (pending > 0) {
                Button(onStart) { Text(batchLabel(pending)) }
                Text("Keep the app open while it runs.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else Text("All your recent games are analysed.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CardBox(content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.fillMaxWidth().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) { content() }
    }
}
