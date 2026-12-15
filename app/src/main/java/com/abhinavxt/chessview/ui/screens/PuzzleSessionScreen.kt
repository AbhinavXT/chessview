package com.abhinavxt.chessview.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.ui.components.BackTopBar
import com.abhinavxt.chessview.ui.components.ChessBoard
import com.abhinavxt.chessview.ui.components.EmptyState
import com.abhinavxt.chessview.ui.components.MoveInput
import com.abhinavxt.chessview.ui.components.PromotionPicker
import com.abhinavxt.chessview.ui.components.TapResult
import com.abhinavxt.chessview.ui.theme.Spacing
import com.abhinavxt.chessview.ui.theme.results
import com.abhinavxt.chessview.ui.viewmodel.Phase
import com.abhinavxt.chessview.ui.viewmodel.PuzzleCard
import com.abhinavxt.chessview.ui.viewmodel.PuzzleOutcome
import com.abhinavxt.chessview.ui.viewmodel.PuzzlesViewModel
import com.abhinavxt.chessview.ui.viewmodel.SESSION_SIZE
import kotlinx.coroutines.delay

@Composable
fun PuzzleSessionScreen(vm: PuzzlesViewModel, onOpenGame: (url: String, ply: Int) -> Unit, onBack: () -> Unit) {
    val session by vm.session.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val cursor by vm.cursor.collectAsStateWithLifecycle()
    val s = session
    val index = cursor.index
    val total = s?.cards?.size ?: 0
    Scaffold(topBar = { BackTopBar(if (s != null && index < total) "Puzzle ${index + 1} of $total" else "Puzzles", onBack) }) { padding ->
        when {
            s == null -> EmptyState("Session ended", "Start a new one from the Puzzles tab.", Modifier.padding(padding), "Back" to onBack)
            total == 0 -> EmptyState("Nothing to practise", "No puzzles yet.", Modifier.padding(padding), "Back" to onBack)
            index >= total -> {
                LaunchedEffect(Unit) { vm.refresh() }
                Summary(results.values.count { it }, total, (stats?.due ?: 0) > 0, onBack, { vm.startSession(false) }, Modifier.padding(padding))
            }
            else -> key(s.id, index) {
                PuzzleBody(
                    card = s.cards[index],
                    isLast = index == total - 1,
                    phase = cursor.phase,
                    played = cursor.played,
                    missed = results[index] == false,
                    answer = vm::submit,
                    onTryAgain = vm::tryAgain,
                    onShow = vm::showSolution,
                    preview = { uci -> s.outcome(index, uci) },
                    solution = { s.solution(index) },
                    onNext = vm::next,
                    onOpenGame = onOpenGame,
                    modifier = Modifier.padding(padding),
                )
            }
        }
    }
}

@Composable
private fun PuzzleBody(
    card: PuzzleCard,
    isLast: Boolean,
    phase: Phase,
    played: String?,
    missed: Boolean,
    onTryAgain: () -> Unit,
    onShow: () -> Unit,
    answer: (String) -> PuzzleOutcome,
    preview: (String) -> PuzzleOutcome,
    solution: () -> PuzzleOutcome,
    onNext: () -> Unit,
    onOpenGame: (String, Int) -> Unit,
    modifier: Modifier,
) {
    var tentative by remember { mutableStateOf<String?>(null) } // a wrong move, shown briefly then undone
    val input = remember(card.fen) { MoveInput(card.fen) }
    var selected by remember(card.fen) { mutableStateOf<Int?>(null) }
    var targets by remember(card.fen) { mutableStateOf<Set<Int>>(emptySet()) }
    var promo by remember(card.fen) { mutableStateOf<Pair<Int, Int>?>(null) }

    val outcome: PuzzleOutcome? = when (phase) {
        Phase.ASK -> null
        Phase.SHOWN -> remember { solution() }
        else -> played?.let { remember(it) { preview(it) } }
    }
    val shown = outcome?.takeIf { phase == Phase.CORRECT || phase == Phase.SHOWN }
        ?: tentative?.let { remember(it) { preview(it) } }
    LaunchedEffect(tentative) {
        if (tentative != null) { delay(600); tentative = null }
    }

    fun clear() { selected = null; targets = emptySet() }
    fun submit(uci: String) {
        if (!answer(uci).correct) tentative = uci
    }
    fun tap(i: Int) {
        when (val r = input.tap(i)) {
            is TapResult.Selected -> { selected = r.from; targets = r.targets }
            is TapResult.Move -> { clear(); submit(r.uci) }
            is TapResult.NeedsPromotion -> { clear(); promo = r.from to r.to }
            TapResult.Cleared -> clear()
        }
    }

    promo?.let { (f, t) -> PromotionPicker(f, t, { promo = null; submit(it) }, { promo = null }) }

    val board: @Composable (Modifier) -> Unit = { m ->
        ChessBoard(
            fen = shown?.fenAfter ?: card.fen,
            flipped = card.flipped,
            modifier = m,
            highlight = shown?.highlight ?: card.highlight,
            selected = selected,
            targets = targets,
            onSquareTap = if (phase == Phase.ASK && tentative == null && promo == null) ::tap else null,
        )
    }
    val panel: @Composable () -> Unit = {
        Panel(card, phase, outcome, missed, isLast, onTryAgain = { clear(); onTryAgain() },
            onShow = onShow, onNext = onNext, onOpenGame = onOpenGame)
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            val side = (maxHeight - Spacing.l * 2).coerceIn(120.dp, maxWidth / 2)
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.width(side + Spacing.l * 2).fillMaxHeight().padding(Spacing.l)) { board(Modifier.size(side)) }
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = Spacing.l, end = Spacing.l, bottom = Spacing.l),
                    verticalArrangement = Arrangement.spacedBy(Spacing.m),
                ) { panel() }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Box(Modifier.fillMaxWidth(), Alignment.Center) { board(Modifier) }
                panel()
            }
        }
    }
}

@Composable
private fun Panel(
    card: PuzzleCard,
    phase: Phase,
    outcome: PuzzleOutcome?,
    missed: Boolean,
    isLast: Boolean,
    onTryAgain: () -> Unit,
    onShow: () -> Unit,
    onNext: () -> Unit,
    onOpenGame: (String, Int) -> Unit,
) {
    PanelCard {
        Text(if (card.flipped) "Black to move" else "White to move", style = MaterialTheme.typography.titleSmall)
        Text(card.prompt, style = MaterialTheme.typography.bodyLarge)
        if (outcome != null) {
            val colour = when {
                outcome.correct -> MaterialTheme.results.win
                phase == Phase.SHOWN -> MaterialTheme.colorScheme.onSurface
                else -> MaterialTheme.colorScheme.error
            }
            Text(if (outcome.correct && missed) "Correct \u2014 counted as missed" else outcome.title, style = MaterialTheme.typography.titleMedium, color = colour)
            outcome.detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        } else {
            Text("Tap a piece, then a square.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    when (phase) {
        Phase.ASK -> OutlinedButton(onShow) { Text("Show solution") }
        Phase.WRONG -> Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Button(onTryAgain) { Text("Try again") }
            OutlinedButton(onShow) { Text("Show solution") }
        }
        Phase.CORRECT, Phase.SHOWN -> Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Button(onNext) { Text(if (isLast) "Finish" else "Next") }
            val url = card.gameUrl
            if (url != null && card.gamePly != null) OutlinedButton({ onOpenGame(url, card.gamePly) }) { Text("Open game") }
        }
    }
}

@Composable
private fun Summary(solved: Int, total: Int, moreDue: Boolean, onDone: () -> Unit, onMore: () -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxSize().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        PanelCard {
            Text("Session complete", style = MaterialTheme.typography.titleLarge)
            Text("$solved / $total solved", style = MaterialTheme.typography.headlineSmall)
            if (solved < total) Text("Missed puzzles stay due until you solve them first try.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Button(onDone) { Text("Done") }
            if (moreDue) OutlinedButton(onMore) { Text("Next $SESSION_SIZE") }
        }
    }
}

@Composable
private fun PanelCard(content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.fillMaxWidth().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) { content() }
    }
}
