package com.abhinavxt.chessview.ui.screens

import com.abhinavxt.chessview.ui.viewmodel.TacticsMode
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.produceState
import com.abhinavxt.chessview.chess.LineSource
import com.abhinavxt.chessview.chess.Variation
import com.abhinavxt.chessview.chess.sqIndex
import com.abhinavxt.chessview.ui.viewmodel.FREE_HINTS
import com.abhinavxt.chessview.ui.viewmodel.Hint
import com.abhinavxt.chessview.ui.viewmodel.Lesson
import com.abhinavxt.chessview.ui.viewmodel.MAX_HINT
import com.abhinavxt.chessview.ui.viewmodel.MissReason
import com.abhinavxt.chessview.ui.viewmodel.causeLabel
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.ui.components.BackTopBar
import com.abhinavxt.chessview.ui.components.ChessBoard
import com.abhinavxt.chessview.ui.components.EmptyState
import com.abhinavxt.chessview.ui.components.rememberBoardInput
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
    val reasons by vm.reasons.collectAsStateWithLifecycle()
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
                    hints = cursor.hints,
                    hintFor = { level -> s.hint(index, level) },
                    onHint = vm::hint,
                    loadLesson = { vm.lesson(index) },
                    reason = vm.reasonFor(index, reasons),
                    onReason = { r -> vm.setReason(index, r) },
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
    hints: Int,
    hintFor: (Int) -> Hint?,
    onHint: () -> Unit,
    loadLesson: suspend () -> Lesson?,
    reason: MissReason?,
    onReason: (MissReason?) -> Unit,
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

    val done = phase == Phase.CORRECT || phase == Phase.SHOWN
    val lesson by produceState<Lesson?>(null, done) { value = if (done) loadLesson() else null }
    // A lesson line being played on the board: its start position and where we are in it.
    var line by remember { mutableStateOf<Pair<String, Variation>?>(null) }
    val lv = line
    val lineFen = lv?.let { (base, v) -> if (v.idx < 0) base else v.fens(base).getOrNull(v.idx) ?: base }
    val hint = hints.takeIf { it > 0 && phase != Phase.CORRECT && phase != Phase.SHOWN }?.let { hintFor(it) }
    val hintMarks = if (hints >= 2) hintFor(hints)?.highlight else null

    SessionBoard(
        fen = lineFen ?: shown?.fenAfter ?: card.fen,
        flipped = card.flipped,
        highlight = if (lv != null) lv.second.ucis.getOrNull(lv.second.idx)?.let { u -> if (u.length >= 4) sqIndex(u.substring(0, 2)) to sqIndex(u.substring(2, 4)) else null }
        else shown?.highlight ?: hintMarks ?: card.highlight,
        inputEnabled = if (lv != null) true else phase == Phase.ASK && tentative == null,
        onMove = { uci ->
            val cur = line
            if (cur != null) line = cur.first to cur.second.play(uci, cur.first)
            else if (!answer(uci).correct) tentative = uci
        },
        modifier = modifier,
        underBoard = { if (lv != null) LineControls(lv, onStep = { d -> line = line?.let { it.first to it.second.step(d) } }, onClose = { line = null }) },
    ) {
        Panel(card, phase, outcome, missed, isLast, onTryAgain = onTryAgain, onShow = onShow, onNext = onNext, onOpenGame = onOpenGame, hint = hint, hints = hints, onHint = onHint)
        if (done) lesson?.let { l ->
            LessonCard(l, reason, onReason, onPlay = { base, ucis, src -> line = base to Variation(0, ucis, -1, src) }, playing = lv != null)
        }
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
    hidePieces: Boolean = false,
    underBoard: @Composable () -> Unit = {},
    panel: @Composable () -> Unit,
) {
    val input = rememberBoardInput(fen, inputEnabled && !hidePieces, onMove)
    val board: @Composable (Modifier) -> Unit = { m ->
        ChessBoard(
            fen = fen,
            flipped = flipped,
            modifier = m,
            highlight = highlight,
            selected = input.selected,
            targets = input.targets,
            onSquareTap = input.onTap,
            hidePieces = hidePieces,
            finalPosition = false,
        )
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            val side = (maxHeight - Spacing.l * 2).coerceIn(120.dp, maxWidth / 2)
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(side + Spacing.l * 2).fillMaxHeight().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    board(Modifier.size(side)); underBoard()
                }
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = Spacing.l, end = Spacing.l, bottom = Spacing.l),
                    verticalArrangement = Arrangement.spacedBy(Spacing.m),
                ) { panel() }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Box(Modifier.fillMaxWidth(), Alignment.Center) { board(Modifier) }
                underBoard()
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
    hint: Hint?,
    hints: Int,
    onHint: () -> Unit,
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
        hint?.let {
            Text(it.text, style = MaterialTheme.typography.titleSmall)
            if (hints > FREE_HINTS) Text("Hints from here on count this puzzle as missed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    val hintButton: @Composable () -> Unit = {
        if (hints < MAX_HINT) OutlinedButton(onHint) { Text(if (hints == 0) "Hint" else "Another hint (counts as missed)") }
    }
    when (phase) {
        Phase.ASK -> Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            hintButton()
            OutlinedButton(onShow) { Text("Show solution") }
        }
        Phase.WRONG -> Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Button(onTryAgain) { Text("Try again") }
            hintButton()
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
private fun LineControls(line: Pair<String, Variation>, onStep: (Int) -> Unit, onClose: () -> Unit) {
    val (base, v) = line
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            "Move ${v.idx + 1} of ${v.ucis.size}: " + v.sans(base).take(v.idx + 1).lastOrNull().orEmpty().ifEmpty { "start" },
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            OutlinedButton({ onStep(-1) }, enabled = v.idx >= 0) { Text("\u25C0", Modifier.semantics { contentDescription = "Previous move" }) }
            OutlinedButton({ onStep(1) }, enabled = v.idx < v.ucis.lastIndex) { Text("\u25B6", Modifier.semantics { contentDescription = "Next move" }) }
            OutlinedButton(onClose) { Text("\u2715", Modifier.semantics { contentDescription = "Close line" }) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LessonCard(
    l: Lesson, reason: MissReason?, onReason: (MissReason?) -> Unit,
    onPlay: (String, List<String>, LineSource) -> Unit, playing: Boolean,
) {
    PanelCard {
        Text(l.title, style = MaterialTheme.typography.titleMedium)
        causeLabel(l.cause)?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary) }
        l.facts.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        if (!playing) FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            if (l.allowed.isNotEmpty()) OutlinedButton({ onPlay(l.allowedFen, l.allowed, LineSource.ENGINE_REFUTATION) }) { Text("Play what it allowed \u25B6") }
            if (l.better.isNotEmpty()) OutlinedButton({ onPlay(l.betterFen, l.better, LineSource.ENGINE_BEST) }) { Text("Play the better line \u25B6") }
        }
        l.tip?.let { Text("Habit: $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
        Text("Why did you miss it?", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            MissReason.entries.forEach { r -> FilterChip(r == reason, { onReason(if (r == reason) null else r) }, label = { Text(r.label) }) }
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
fun TacticsSessionScreen(vm: TacticsViewModel, theme: String?, mode: TacticsMode, blind: Boolean, onOpenLichess: (id: String) -> Unit, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(theme, mode) { vm.ensureStarted(theme, mode) }
    // Blindfold: the pieces show for BLIND_SHOW_MS (or until "Hide now"), then the board is empty until the puzzle is answered.
    var hiddenId by rememberSaveable { mutableStateOf("") }
    var peekedId by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(blind, ui.puzzleId) { // keyed on the puzzle only, so a CORRECT to ASK step does not restart the view
        if (blind && ui.puzzleId.isNotEmpty() && hiddenId != ui.puzzleId) { delay(BLIND_SHOW_MS); hiddenId = ui.puzzleId }
    }
    val hide = blind && hiddenId == ui.puzzleId && peekedId != ui.puzzleId && ui.phase in setOf(TPhase.ASK, TPhase.WRONG, TPhase.CORRECT)
    val head = ui.puzzleNo.takeIf { it > 0 && ui.phase != TPhase.COMPLETE }?.let { "Puzzle $it of ${ui.puzzleOf}" } ?: "Tactics"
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
                    Text(if (mode == TacticsMode.WOODPECKER) "Woodpecker" else "Session complete", style = MaterialTheme.typography.titleLarge)
                    if (mode == TacticsMode.WOODPECKER) Text(ui.title, style = MaterialTheme.typography.titleMedium)
                    Text("${ui.sessionSolved} solved, ${ui.sessionMissed} missed", style = MaterialTheme.typography.headlineSmall)
                    Text(ui.rating + if (ui.ratingChange != 0) " (${if (ui.ratingChange > 0) "+" else ""}${ui.ratingChange})" else "", style = MaterialTheme.typography.bodyMedium)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    if (mode != TacticsMode.WOODPECKER) Button(vm::another) { Text("Another $TACTICS_SESSION_SIZE") }
                    OutlinedButton(onBack) { Text("Done") }
                }
            }
            else -> SessionBoard(
                fen = ui.fen, hidePieces = hide, flipped = ui.flipped, highlight = if (hide) null else ui.highlight,
                inputEnabled = !blind && ui.phase == TPhase.ASK && !ui.locked,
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
                        else -> Text(if (blind) "Type your move in algebraic notation, e.g. Nf3." else "Tap a piece, then a square.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    ui.themes?.let { Text("Themes: $it", style = MaterialTheme.typography.bodyMedium) }
                    if (blind && ui.history.isNotEmpty()) Text(ui.history, style = MaterialTheme.typography.bodyLarge)
                }
                if (blind && ui.phase == TPhase.ASK) BlindMoveInput(
                    key = ui.fen, hidden = hide, enabled = !ui.locked, onSan = vm::submitSan,
                    onHide = { hiddenId = ui.puzzleId }, onPeek = { peekedId = ui.puzzleId; vm.peek() },
                )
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

const val BLIND_SHOW_MS = 10_000L

/** SAN entry for blindfold play; [onSan] returns false for a move that is not legal, which is not counted. */
@Composable
private fun BlindMoveInput(key: String, hidden: Boolean, enabled: Boolean, onSan: (String) -> Boolean, onHide: () -> Unit, onPeek: () -> Unit) {
    var text by remember(key) { mutableStateOf("") }
    var error by remember(key) { mutableStateOf(false) }
    val send = { if (text.isNotBlank()) { error = !onSan(text); if (!error) text = "" } }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        androidx.compose.material3.OutlinedTextField(
            value = text, onValueChange = { text = it; error = false }, label = { Text("Your move (SAN)") },
            singleLine = true, isError = error, enabled = enabled,
            supportingText = if (error) ({ Text("Not a legal move") }) else null,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { send() }),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Button(send, enabled = enabled) { Text("Move") }
            if (hidden) OutlinedButton(onPeek, enabled = enabled) { Text("Peek (counts as a miss)") }
            else OutlinedButton(onHide) { Text("Hide now") }
        }
    }
}
