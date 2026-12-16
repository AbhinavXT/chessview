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
import androidx.compose.material3.LinearProgressIndicator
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
import android.widget.Toast
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.chess.sqName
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
import com.abhinavxt.chessview.data.puzzles.TacticsImportState
import com.abhinavxt.chessview.data.puzzles.themeName
import com.abhinavxt.chessview.ui.viewmodel.TACTICS_SESSION_SIZE
import com.abhinavxt.chessview.ui.viewmodel.TPhase
import com.abhinavxt.chessview.ui.viewmodel.TacticsViewModel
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

    SessionBoard(
        fen = shown?.fenAfter ?: card.fen,
        flipped = card.flipped,
        highlight = shown?.highlight ?: card.highlight,
        inputEnabled = phase == Phase.ASK && tentative == null,
        onMove = { uci -> if (!answer(uci).correct) tentative = uci },
        modifier = modifier,
    ) {
        Panel(card, phase, outcome, missed, isLast, onTryAgain = onTryAgain, onShow = onShow, onNext = onNext, onOpenGame = onOpenGame)
    }
}

/** The board with tap-to-move input plus a side or lower panel; shared by every puzzle source. */
@Composable
internal fun SessionBoard(
    fen: String,
    flipped: Boolean,
    highlight: Pair<Int, Int>?,
    inputEnabled: Boolean,
    onMove: (String) -> Unit,
    modifier: Modifier,
    panel: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val input = remember(fen) { MoveInput(fen) }
    var selected by remember(fen) { mutableStateOf<Int?>(null) }
    var targets by remember(fen) { mutableStateOf<Set<Int>>(emptySet()) }
    var promo by remember(fen) { mutableStateOf<Pair<Int, Int>?>(null) }

    fun clear() { selected = null; targets = emptySet() }
    fun tap(i: Int) {
        when (val r = input.tap(i)) {
            is TapResult.Selected -> { selected = r.from; targets = r.targets }
            is TapResult.Move -> { clear(); onMove(r.uci) }
            is TapResult.NeedsPromotion -> { clear(); promo = r.from to r.to }
            TapResult.Cleared -> {
                val own = Position.fromFen(fen).let { p -> p.pieceAt(sqName(i))?.isUpperCase() == fen.split(' ')[1].equals("w") }
                if (selected == null && own) Toast.makeText(context, "No legal moves for that piece", Toast.LENGTH_SHORT).show()
                clear()
            }
        }
    }

    promo?.let { (f, t) -> PromotionPicker(f, t, { promo = null; onMove(it) }, { promo = null }) }

    val board: @Composable (Modifier) -> Unit = { m ->
        ChessBoard(
            fen = fen,
            flipped = flipped,
            modifier = m,
            highlight = highlight,
            selected = selected,
            targets = targets,
            onSquareTap = if (inputEnabled && promo == null) ::tap else null,
        )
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
internal fun PanelCard(content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.fillMaxWidth().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) { content() }
    }
}

@Composable
fun TacticsSessionScreen(vm: TacticsViewModel, theme: String?, onOpenLichess: (id: String) -> Unit, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(theme) { vm.ensureStarted(theme) }
    val head = ui.puzzleNo.takeIf { it > 0 && ui.phase != TPhase.COMPLETE }?.let { "Puzzle $it of $TACTICS_SESSION_SIZE" } ?: "Tactics"
    Scaffold(topBar = { BackTopBar(theme?.takeIf { ui.puzzleNo > 0 }?.let { "${themeName(it)} \u00b7 $head" } ?: head, onBack) }) { padding ->
        when (ui.phase) {
            TPhase.IDLE, TPhase.LOADING -> if (ui.fen.isEmpty()) {
                val imp by vm.importProgress.collectAsStateWithLifecycle()
                Column(Modifier.padding(padding).fillMaxSize().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                    val p = imp as? TacticsImportState.Importing
                    if (p != null && p.total > 0) {
                        Text("Preparing puzzles\u2026 ${"%,d".format(p.read)} / ${"%,d".format(p.total)}")
                        LinearProgressIndicator(progress = { p.read.toFloat() / p.total }, modifier = Modifier.fillMaxWidth())
                    } else {
                        Text("Preparing puzzles\u2026")
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            } else SessionBoard( // the opponent's move is about to be played on this position
                fen = ui.fen, flipped = ui.flipped, highlight = null, inputEnabled = false,
                onMove = vm::submit, modifier = Modifier.padding(padding),
            ) {
                PanelCard { Text(ui.prompt, style = MaterialTheme.typography.titleSmall); Text(ui.rating, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            TPhase.EMPTY -> EmptyState("No puzzle available", ui.title, Modifier.padding(padding), if (ui.retryable) "Retry" to vm::next else "Back" to onBack)
            TPhase.COMPLETE -> Column(Modifier.padding(padding).fillMaxSize().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                PanelCard {
                    Text("Session complete", style = MaterialTheme.typography.titleLarge)
                    Text("${ui.sessionSolved} solved, ${ui.sessionMissed} missed", style = MaterialTheme.typography.headlineSmall)
                    Text(ui.rating + if (ui.ratingChange != 0) " (${if (ui.ratingChange > 0) "+" else ""}${ui.ratingChange})" else "", style = MaterialTheme.typography.bodyMedium)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    Button(vm::another) { Text("Another $TACTICS_SESSION_SIZE") }
                    OutlinedButton(onBack) { Text("Done") }
                }
            }
            else -> SessionBoard(
                fen = ui.fen, flipped = ui.flipped, highlight = ui.highlight,
                inputEnabled = ui.phase == TPhase.ASK && !ui.locked,
                onMove = vm::submit, modifier = Modifier.padding(padding),
            ) {
                PanelCard {
                    Text(ui.prompt, style = MaterialTheme.typography.titleSmall)
                    Text(ui.rating, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    when (ui.phase) {
                        TPhase.WRONG -> Text("Not quite", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                        TPhase.SOLVED -> Text(if (ui.counted) "Solved" else "Solved \u2014 counted as missed", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.results.win)
                        TPhase.CORRECT -> Text("Correct \u2014 keep going", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.results.win)
                        TPhase.SHOWN -> {
                            val moves = ui.solution.orEmpty().split(' ').filter { it.isNotEmpty() }
                            Text(if (moves.isEmpty()) "Solution" else "Best move: ${moves[0]}", style = MaterialTheme.typography.titleMedium)
                            if (moves.size > 1) Text("Line: ${moves.joinToString(" ")}", style = MaterialTheme.typography.bodyMedium)
                        }
                        else -> Text("Tap a piece, then a square.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    ui.themes?.let { Text("Themes: $it", style = MaterialTheme.typography.bodyMedium) }
                }
                when (ui.phase) {
                    TPhase.ASK -> OutlinedButton(vm::showSolution, enabled = !ui.locked) { Text("Show solution") }
                    TPhase.WRONG -> Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        Button(vm::tryAgain, enabled = !ui.locked) { Text("Try again") }
                        OutlinedButton(vm::showSolution, enabled = !ui.locked) { Text("Show solution") }
                    }
                    TPhase.SOLVED, TPhase.SHOWN -> Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        Button(vm::next, enabled = !ui.locked) { Text("Next") }
                        OutlinedButton({ onOpenLichess(ui.puzzleId) }) { Text("View on Lichess") }
                    }
                    else -> {}
                }
            }
        }
    }
}
