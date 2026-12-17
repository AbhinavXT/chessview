package com.abhinavxt.chessview.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.FilterChip
import com.abhinavxt.chessview.data.puzzles.GroupBy
import com.abhinavxt.chessview.data.puzzles.causeSummary
import com.abhinavxt.chessview.data.puzzles.PuzzleGroup
import com.abhinavxt.chessview.data.puzzles.Recommendation
import com.abhinavxt.chessview.data.puzzles.themeName
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.material3.CircularProgressIndicator
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.data.database.PuzzleStats
import com.abhinavxt.chessview.data.puzzles.PuzzleRating
import com.abhinavxt.chessview.data.puzzles.TacticsCardState
import com.abhinavxt.chessview.data.puzzles.TacticsStats
import com.abhinavxt.chessview.data.puzzles.cardState
import com.abhinavxt.chessview.data.database.WoodpeckerCycleEntity
import com.abhinavxt.chessview.data.puzzles.woodpeckerSummary
import com.abhinavxt.chessview.ui.viewmodel.WOODPECKER_SIZE
import com.abhinavxt.chessview.ui.viewmodel.TacticsViewModel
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
fun PuzzlesScreen(
    vm: PuzzlesViewModel, tactics: TacticsViewModel, player: String, playerMenu: @Composable RowScope.() -> Unit,
    onStartSession: () -> Unit, onTactics: () -> Unit, onReviewTactics: () -> Unit, onWoodpecker: () -> Unit, onBlindfold: () -> Unit, onThemes: () -> Unit, onTrainTheme: (String) -> Unit, onBlunderCheck: () -> Unit,
    openingDue: Int = 0, onReviewOpenings: () -> Unit = {},
) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val batch by vm.batch.collectAsStateWithLifecycle()
    val pending by vm.pending.collectAsStateWithLifecycle()
    val newPuzzles by vm.newPuzzles.collectAsStateWithLifecycle()
    val importState by tactics.importProgress.collectAsStateWithLifecycle()
    val tStats by tactics.stats.collectAsStateWithLifecycle(null)
    val organised by vm.organised.collectAsStateWithLifecycle()
    var groupBy by rememberSaveable { mutableStateOf(GroupBy.THEME) }
    val myDue by vm.dueReviews.collectAsStateWithLifecycle()
    val tDue by tactics.dueCount.collectAsStateWithLifecycle(0)
    val tRating by tactics.ratingFlow.collectAsStateWithLifecycle()
    val wpCycles by tactics.woodpecker.collectAsStateWithLifecycle(emptyList())
    LaunchedEffect(Unit) { vm.onTabShown() }

    Scaffold(topBar = { TopAppBar(title = { Text("Puzzles", style = MaterialTheme.typography.titleLarge) }, actions = playerMenu) }) { padding ->
        val s = stats
        if (s == null) {
            Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        val noMistakes = s.total == 0 && batch == null
        LazyColumn(
            Modifier.padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            if (myDue + tDue + openingDue > 0) item { ReviewDueCard(myDue, tDue, openingDue, { vm.startReview(onStartSession) }, onReviewTactics, onReviewOpenings) }
            item { TacticsCard(cardState(importState), tStats, tRating, onTactics, onThemes, onBlindfold, tactics::retryImport) }
            if (cardState(importState) == TacticsCardState.Ready) item { WoodpeckerCard(wpCycles, onWoodpecker, tactics::newWoodpeckerSet) }
            item {
                CardBox {
                    Text("Blunder check", style = MaterialTheme.typography.titleMedium)
                    Text("Spot what your opponent threatens before you move: tap a square involved in their threat.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onBlunderCheck) { Text("Start") }
                }
            }
            item { RecommendedCard(organised?.recommendations.orEmpty(), onTrainTheme) }
            if (noMistakes) item {
                CardBox {
                    Text("No puzzles from $player's games yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (pending > 0) "Analyse some of your games and your mistakes become puzzles."
                        else "Your analysed games have no puzzle-worthy mistakes yet. Import more games to analyse.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (pending > 0) Button(vm::startBatch) { Text(batchLabel(pending)) }
                }
            } else {
            if (s.total > 0) {
                item { StatsCard(s) }
                item { StartCard(s, onStart = { vm.startSession(false, onStartSession) }, onPractise = { vm.startSession(true, onStartSession) }) }
            }
            organised?.let { o ->
                item { GroupsCard(groupBy, { groupBy = it }, o.groups[groupBy].orEmpty()) { g -> vm.startGroupSession(g, onStartSession) } }
            }
            item { BatchCard(batch, pending, newPuzzles, vm::startBatch, vm::cancelBatch) }
            }
        }
    }
}

private fun batchLabel(n: Int) = "Analyse next $n games (~${minutes(n)} min)"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewDueCard(mine: Int, tactics: Int, openings: Int, onMine: () -> Unit, onTactics: () -> Unit, onOpenings: () -> Unit) {
    CardBox {
        Text("Review due", style = MaterialTheme.typography.titleMedium)
        Text("Due for practice today.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            if (mine > 0) Button(onMine) { Text("Your puzzles ($mine)") }
            if (tactics > 0) OutlinedButton(onTactics) { Text("Tactics ($tactics)") }
            if (openings > 0) OutlinedButton(onOpenings) { Text("Openings ($openings)") }
        }
    }
}

@Composable
private fun WoodpeckerCard(cycles: List<WoodpeckerCycleEntity>, onStart: () -> Unit, onNewSet: () -> Unit) {
    val last = cycles.lastOrNull()
    val finished = last != null && last.done >= last.puzzleIds.split(' ').size
    var confirm by rememberSaveable { mutableStateOf(false) }
    if (confirm) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Start a new set?") },
        text = { Text("This picks $WOODPECKER_SIZE new puzzles and starts again at cycle 1. Your cycle times stay in the old set only.") },
        confirmButton = { Button({ confirm = false; onNewSet() }) { Text("New set") } },
        dismissButton = { OutlinedButton({ confirm = false }) { Text("Cancel") } },
    )
    CardBox {
        Text("Woodpecker", style = MaterialTheme.typography.titleMedium)
        Text(
            woodpeckerSummary(cycles) ?: "$WOODPECKER_SIZE puzzles near your rating, solved again and again, faster each cycle.",
            style = MaterialTheme.typography.bodyMedium.merge(Numeric),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Button(onStart) { Text(if (last == null) "Start" else if (finished) "Next cycle" else "Continue") }
            if (cycles.size > 1 || finished) OutlinedButton({ confirm = true }) { Text("New set") }
        }
    }
}

@Composable
private fun TacticsCard(
    state: TacticsCardState, stats: TacticsStats?, rating: PuzzleRating,
    onStart: () -> Unit, onThemes: () -> Unit, onBlindfold: () -> Unit, onRetry: () -> Unit,
) {
    CardBox {
        Text("Tactics", style = MaterialTheme.typography.titleMedium)
        Text(
            "Rating ${rating.display}${if (rating.provisional) " (provisional)" else ""}" +
                when {
                    stats == null -> " · …"
                    stats.attempts == 0 -> " · No puzzles tried yet"
                    else -> " · ${stats.attempts - stats.failures} of ${stats.attempts} puzzles solved"
                },
            style = MaterialTheme.typography.bodyMedium.merge(Numeric),
        )
        when (state) {
            is TacticsCardState.Importing -> {
                if (state.total > 0) LinearProgressIndicator(progress = { state.read / state.total.toFloat() }, Modifier.fillMaxWidth())
                else LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Preparing puzzles…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            is TacticsCardState.Error -> {
                Text(state.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                Button(onRetry) { Text("Retry") }
            }
            TacticsCardState.Ready -> Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Button(onStart) { Text("Start") }
                OutlinedButton(onThemes) { Text("Train by theme") }
                OutlinedButton(onBlindfold) { Text("Blindfold") }
            }
        }
        Text("Puzzles from the Lichess open database (CC0).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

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
            Text("Carries on in the background.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onCancel) { Text("Cancel") }
        } else {
            if (batch?.finished == true && newPuzzles != null) Text(plural(newPuzzles, "new puzzle"), style = MaterialTheme.typography.bodyMedium)
            if (pending > 0) {
                Button(onStart) { Text(batchLabel(pending)) }
                Text("Runs in the background; a notification shows progress.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else Text("All your recent games are analysed.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RecommendedCard(recs: List<Recommendation>, onTrain: (String) -> Unit) {
    CardBox {
        Text("Recommended for you", style = MaterialTheme.typography.titleMedium)
        if (recs.isEmpty()) Text("Analyse some games to get recommendations", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        recs.forEach { r ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(themeName(r.theme), style = MaterialTheme.typography.bodyLarge)
                    Text(r.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton({ onTrain(r.theme) }) { Text("Train") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupsCard(by: GroupBy, onBy: (GroupBy) -> Unit, groups: List<PuzzleGroup>, onStart: (PuzzleGroup) -> Unit) {
    CardBox {
        Text("Practise by group", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            listOf(GroupBy.THEME to "By theme", GroupBy.PHASE to "By phase", GroupBy.OPENING to "By opening", GroupBy.CAUSE to "By cause").forEach { (g, label) ->
                FilterChip(by == g, { onBy(g) }, { Text(label) })
            }
        }
        if (by == GroupBy.CAUSE) causeSummary(groups.flatMap { it.puzzles })?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        if (groups.isEmpty()) Text("Your puzzles appear here after analysing games", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        groups.forEach { g ->
            Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Practise ${g.name}", role = Role.Button) { onStart(g) }.padding(vertical = Spacing.s), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(g.name, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "${g.total} puzzle${if (g.total == 1) "" else "s"} · ${g.due} due" + (g.solvedPct?.let { " · first try $it%" } ?: ""),
                        style = MaterialTheme.typography.bodySmall.merge(Numeric), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun CardBox(content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.fillMaxWidth().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) { content() }
    }
}
