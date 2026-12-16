package com.abhinavxt.chessview.ui.screens.review

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.abhinavxt.chessview.data.analysis.Classification
import com.abhinavxt.chessview.data.analysis.isFlaw
import com.abhinavxt.chessview.data.analysis.parseClassification
import com.abhinavxt.chessview.data.analysis.Explanation
import com.abhinavxt.chessview.data.analysis.GameSummary
import com.abhinavxt.chessview.data.analysis.SideSummary
import com.abhinavxt.chessview.data.analysis.Phase
import com.abhinavxt.chessview.data.insights.Spent
import com.abhinavxt.chessview.data.insights.formatSpent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import com.abhinavxt.chessview.ui.components.ClassificationBadge
import com.abhinavxt.chessview.ui.components.EngineLine
import com.abhinavxt.chessview.ui.components.EngineLines
import com.abhinavxt.chessview.ui.components.bestLine
import com.abhinavxt.chessview.ui.components.classificationColour
import com.abhinavxt.chessview.ui.components.formatAccuracy
import com.abhinavxt.chessview.ui.components.labelName
import com.abhinavxt.chessview.ui.theme.Numeric
import com.abhinavxt.chessview.ui.theme.Spacing
import com.abhinavxt.chessview.ui.viewmodel.LinesUi

@Composable
internal fun ReviewCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.fillMaxWidth().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) { content() }
    }
}

/**
 * The move just played ([before] is the position it was played from, [after] the one it led to): badge, name, what
 * the engine preferred, the score change and, when there is one, the plain-language explanation.
 */
@Composable
internal fun MoveCard(index: Int, san: String?, before: PlyAnalysisEntity?, after: PlyAnalysisEntity?, explanation: Explanation?, analysed: Boolean, spent: Spent? = null, bookText: String? = null) {
    ReviewCard {
        val c = parseClassification(before?.classification)
        if (index < 0) {
            Text("Start position", style = MaterialTheme.typography.titleMedium)
            Text(
                if (analysed) "Step forward to see how each move was rated." else "Analyse the game to rate every move.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@ReviewCard
        }
        val name = moveLabel(index, san ?: before?.san ?: "")
        val extra = @Composable {
            spent?.let { Text(formatSpent(it.secs) + if (it.long) " · long think" else "", style = MaterialTheme.typography.bodySmall.merge(Numeric), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            bookText?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
        if (c == null || before == null) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            extra()
            if (!analysed) Text("Move not classified yet — analyse the game to rate every move", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@ReviewCard
        }
        val colour = classificationColour(c)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            ClassificationBadge(c, size = 28.dp)
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text(verdictName(c), style = MaterialTheme.typography.bodyMedium, color = colour, fontWeight = FontWeight.SemiBold)
            }
            if (after != null && c.isFlaw) {
                val whiteMoved = before.fen.split(' ').getOrNull(1) != "b"
                Text(scoreChangeText(before.cp, before.mate, after.cp, after.mate, whiteMoved), style = MaterialTheme.typography.titleSmall.merge(Numeric), color = colour)
            }
        }
        val better = remember(before) { before.bestMove?.let { bestLine(before.fen, it, 1).ifEmpty { null } } }
        if (better != null && c.isFlaw) {
            Text("Better was $better", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            if (c != null) Row(horizontalArrangement = Arrangement.spacedBy(Spacing.l), verticalAlignment = Alignment.CenterVertically) {
                LegendDot(classificationColour(Classification.BLUNDER), "Played")
                LegendDot(classificationColour(Classification.BEST), "Better")
            }
        }
        extra()
        explanation?.let { Text(it.text, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun LegendDot(colour: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Box(Modifier.size(10.dp).background(colour, CircleShape))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun verdictName(c: Classification) = when (c) {
    Classification.BEST -> "Best move"
    Classification.GOOD -> "Good move"
    Classification.GREAT -> "Great move"
    else -> c.name.lowercase().replaceFirstChar { it.uppercase() }
}

/** Maps the view model's lines state onto the collapsible panel. */
@Composable
internal fun LinesPanel(state: LinesUi, expanded: Boolean, onToggle: () -> Unit) {
    val lines: List<EngineLine>; val depth: Int?; val loading: Boolean; val message: String?
    when (state) {
        is LinesUi.Off, is LinesUi.Idle -> { lines = emptyList(); depth = null; loading = state is LinesUi.Idle; message = null }
        is LinesUi.Loading -> {
            lines = listOfNotNull(state.first); depth = null
            loading = !state.waitingForAnalysis
            message = if (state.waitingForAnalysis) "Lines appear when the analysis finishes" else null
        }
        is LinesUi.Ready -> {
            lines = state.lines; depth = state.depth.takeIf { it > 0 }; loading = false
            message = state.note ?: if (state.lines.isEmpty()) "No lines available" else null
        }
        is LinesUi.Error -> { lines = emptyList(); depth = null; loading = false; message = state.message }
    }
    ReviewCard { EngineLines(lines, expanded, onToggle, depth = depth, loading = loading, message = message) }
}

private val PHASE_NAMES = mapOf(Phase.OPENING to "Opening", Phase.MIDDLEGAME to "Middlegame", Phase.ENDGAME to "Endgame")

/** Our own accuracy per side, counts per classification, my mistakes by phase and tappable turning points. */
@Composable
internal fun SummaryCard(
    s: GameSummary, mySideWhite: Boolean, turning: List<Pair<Int, String>>,
    bookText: String?, onJump: (Int) -> Unit, onClass: (Classification, Boolean) -> Unit,
) {
    ReviewCard {
        Text("Game summary", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth()) {
            AccuracyBlock("White", s.white, Modifier.weight(1f))
            AccuracyBlock("Black", s.black, Modifier.weight(1f))
        }
        Text("Accuracy from Stockfish on this device, so it differs from chess.com's.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        countRows(s).forEach { (c, w, b) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                ClassificationBadge(c, size = 20.dp)
                Text(verdictName(c), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                CountCell(c, "White", w, Modifier.weight(0.4f)) { onClass(c, true) }
                CountCell(c, "Black", b, Modifier.weight(0.4f)) { onClass(c, false) }
            }
        }
        bookText?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        val mine = if (mySideWhite) s.white else s.black
        Text("Your mistakes and blunders by phase", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth()) {
            Phase.entries.forEach { p ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${mine.badByPhase[p] ?: 0}", style = MaterialTheme.typography.headlineSmall.merge(Numeric))
                    Text(PHASE_NAMES.getValue(p), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (turning.isNotEmpty()) {
            Text("Turning points", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                turning.forEach { (ply, label) -> AssistChip(onClick = { onJump(ply) }, label = { Text(label) }) }
            }
        }
    }
}

/** A classification count; tapping it jumps to that player's next move of the class. A zero count is plain text. */
@Composable
private fun CountCell(c: Classification, side: String, n: Int, modifier: Modifier, onClick: () -> Unit) {
    val desc = if (n > 0) "${className(c)}s by $side: $n, tap to go to the next" else "${className(c)}s by $side: 0"
    Text(
        "$n",
        modifier.heightIn(min = 48.dp).then(if (n > 0) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics { contentDescription = desc }.padding(vertical = Spacing.m),
        style = MaterialTheme.typography.bodyMedium.merge(Numeric).let { if (n > 0) it.copy(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold) else it },
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun AccuracyBlock(side: String, s: SideSummary, modifier: Modifier) {
    val phases = Phase.entries.joinToString(" · ") { "${PHASE_NAMES.getValue(it)} ${formatAccuracy(s.accuracyByPhase[it])}" }
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = "$side accuracy ${formatAccuracy(s.accuracy)}. $phases" }, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(formatAccuracy(s.accuracy), style = MaterialTheme.typography.headlineMedium.merge(Numeric))
        Text(side, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Phase.entries.forEach {
            Text("${PHASE_NAMES.getValue(it)} ${formatAccuracy(s.accuracyByPhase[it])}", style = MaterialTheme.typography.bodySmall.merge(Numeric), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Quick/Deep controls, progress while running, and what an analysis gives when there is none yet. */
@Composable
internal fun AnalyseCard(
    standardRules: Boolean, running: Boolean, done: Int, total: Int, complete: Boolean, started: Boolean,
    mode: Pair<String, Int>?, error: String?, onAnalyse: (deep: Boolean) -> Unit,
) {
    var wasRunning by remember { mutableStateOf(false) }
    var justFinished by remember { mutableStateOf(false) }
    LaunchedEffect(running) { if (running) wasRunning = true else if (wasRunning) justFinished = true }
    ReviewCard {
        Text("Analysis", style = MaterialTheme.typography.titleMedium)
        when {
            !standardRules -> Text("Only standard chess games can be analysed.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            running -> {
                LinearProgressIndicator(progress = { (done.toFloat() / total).coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
                Text("Analysing, $done of $total positions", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            complete -> {
                Text(
                    (mode?.let { "${it.first} analysis, depth ${it.second}" } ?: "Analysed") + if (justFinished) ". Analysis finished, results updated." else "",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (mode?.first != "Deep") {
                    OutlinedButton({ onAnalyse(true) }) { Text("Analyse deeper") }
                    Text("A deeper search takes ${analysisEstimate(total, true)} and can change some ratings.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            else -> {
                if (!started) Text(
                    "Stockfish rates every move, draws the evaluation graph, explains mistakes, shows accuracy and creates puzzles from your errors. It runs on your phone and carries on if you leave this screen.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    Button({ onAnalyse(false) }) { Text(if (error != null) "Retry" else "Analyse (Quick)") }
                    OutlinedButton({ onAnalyse(true) }) { Text("Analyse (Deep)") }
                }
                Text("Quick takes ${analysisEstimate(total, false)}, Deep ${analysisEstimate(total, true)}.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
