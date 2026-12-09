package com.abhinavxt.chessview.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.R
import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.chess.sqIndex
import com.abhinavxt.chessview.data.analysis.Classification
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import com.abhinavxt.chessview.data.insights.MyGame
import com.abhinavxt.chessview.data.insights.Outcome
import com.abhinavxt.chessview.data.insights.PgnParser
import com.abhinavxt.chessview.data.insights.Side
import com.abhinavxt.chessview.ui.components.BackTopBar
import com.abhinavxt.chessview.ui.components.ChessBoard
import com.abhinavxt.chessview.ui.components.EmptyState
import com.abhinavxt.chessview.ui.components.EvalGraph
import com.abhinavxt.chessview.ui.components.classificationColour
import com.abhinavxt.chessview.ui.components.evalText
import com.abhinavxt.chessview.ui.components.verdictText
import com.abhinavxt.chessview.ui.components.winSeries
import com.abhinavxt.chessview.ui.components.MoveList
import com.abhinavxt.chessview.ui.components.ResultBadge
import com.abhinavxt.chessview.ui.components.SideDot
import com.abhinavxt.chessview.ui.components.formatAccuracy
import com.abhinavxt.chessview.ui.components.formatDate
import com.abhinavxt.chessview.ui.components.formatDelta
import com.abhinavxt.chessview.ui.components.label
import com.abhinavxt.chessview.ui.theme.Numeric
import com.abhinavxt.chessview.ui.theme.Spacing
import com.abhinavxt.chessview.ui.viewmodel.GamesViewModel
import com.abhinavxt.chessview.ui.viewmodel.Review
import kotlinx.coroutines.launch

@Composable
fun GameDetailScreen(vm: GamesViewModel, url: String, onBack: () -> Unit) {
    val insights by vm.insights.collectAsStateWithLifecycle()
    val g = insights?.byUrl?.get(url)
    val context = LocalContext.current
    Scaffold(
        topBar = {
            BackTopBar(g?.let { "vs ${it.opponent}" } ?: "Game", onBack) {
                if (g != null) {
                    IconButton(onClick = { openOnChessCom(context, g.url) }) {
                        Icon(painterResource(R.drawable.ic_open_in_new), "Open on chess.com")
                    }
                    IconButton(onClick = { sharePgn(context, g) }) {
                        Icon(painterResource(R.drawable.ic_share), "Share PGN")
                    }
                }
            }
        },
    ) { padding ->
        when {
            insights == null -> Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
            g == null -> EmptyState("Game not found", "This game is no longer in your library.", Modifier.padding(padding), "Back" to onBack)
            else -> {
                val moves = remember(g.url) { PgnParser.parse(g.entity.pgn).sanMoves }
                val review by remember(url) { vm.review(url) }.collectAsStateWithLifecycle(null)
                GameDetail(g, moves, review, { vm.analyse(url) }, Modifier.padding(padding))
            }
        }
    }
}

private fun openOnChessCom(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (_: ActivityNotFoundException) {
    } catch (_: IllegalArgumentException) {
    }
}

private fun sharePgn(context: Context, g: MyGame) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, g.entity.pgn)
        .putExtra(Intent.EXTRA_SUBJECT, "${g.entity.whiteUsername} vs ${g.entity.blackUsername}, ${formatDate(g.endTime)}")
    try {
        context.startActivity(Intent.createChooser(send, "Share PGN"))
    } catch (_: ActivityNotFoundException) {
    }
}

/** What the board, controls and cards need; [cur] is the position index 0..plies.size. */
private class ReviewState(
    val game: MyGame, val review: Review?, val cur: Int, val onSelect: (Int) -> Unit, val onAnalyse: () -> Unit,
) {
    val plies get() = review?.plies.orEmpty()
    val fen get() = when {
        plies.isEmpty() -> game.entity.finalFen
        cur < plies.size -> plies[cur].fenBefore
        else -> plies.last().fenAfter
    }
    val highlight get() = plies.getOrNull(cur - 1)?.uci?.takeIf { it.length >= 4 }?.let { sqIndex(it.substring(0, 2)) to sqIndex(it.substring(2, 4)) }
}

@Composable
private fun GameDetail(g: MyGame, moves: List<String>, review: Review?, onAnalyse: () -> Unit, modifier: Modifier) {
    val me = if (g.side == Side.White) g.entity.whiteUsername else g.entity.blackUsername
    var sel by rememberSaveable(g.url) { mutableStateOf<Int?>(null) } // null = final position
    val n = review?.plies?.size ?: 0
    val rs = ReviewState(g, review, (sel ?: n).coerceIn(0, n), { sel = it.coerceIn(0, n) }, onAnalyse)
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            // Landscape: board (sized to the height) on the left, info and moves scroll on the right.
            val side = (maxHeight - Spacing.l * 2 - Spacing.m * 2 - 64.dp).coerceIn(120.dp, maxWidth / 2)
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(side + Spacing.l * 2).fillMaxHeight().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                    PlayerStrip(g.side.other(), g.opponent, g.opponentRating, g.opponentAccuracy)
                    ChessBoard(rs.fen, flipped = g.side == Side.Black, modifier = Modifier.size(side), highlight = rs.highlight)
                    PlayerStrip(g.side, me, g.myRating, g.myAccuracy)
                }
                LazyColumn(
                    Modifier.weight(1f).fillMaxHeight(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(top = Spacing.l, end = Spacing.l, bottom = Spacing.l),
                    verticalArrangement = Arrangement.spacedBy(Spacing.m),
                ) {
                    item { StepControls(rs) }
                    detailCards(rs, moves)
                }
            }
        } else PortraitDetail(rs, me, moves)
    }
}

@Composable
private fun PortraitDetail(rs: ReviewState, me: String, moves: List<String>, modifier: Modifier = Modifier) {
    val g = rs.game
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // Selecting from the list or graph scrolls back up so the board stays in view.
    val picked = ReviewState(g, rs.review, rs.cur, { i -> rs.onSelect(i); scope.launch { listState.animateScrollToItem(0) } }, rs.onAnalyse)
    LazyColumn(
        modifier.fillMaxSize(),
        state = listState,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        item { PlayerStrip(g.side.other(), g.opponent, g.opponentRating, g.opponentAccuracy) }
        item {
            Box(Modifier.fillMaxWidth(), Alignment.Center) {
                ChessBoard(rs.fen, flipped = g.side == Side.Black, highlight = rs.highlight)
            }
        }
        item { PlayerStrip(g.side, me, g.myRating, g.myAccuracy) }
        item { StepControls(rs) }
        detailCards(picked, moves)
    }
}

@Composable
private fun StepControls(rs: ReviewState) {
    val n = rs.plies.size
    if (n == 0) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        StepButton("\u23EE", "First move", rs.cur > 0) { rs.onSelect(0) }
        StepButton("\u25C0", "Previous move", rs.cur > 0) { rs.onSelect(rs.cur - 1) }
        StepButton("\u25B6", "Next move", rs.cur < n) { rs.onSelect(rs.cur + 1) }
        StepButton("\u23ED", "Last move", rs.cur < n) { rs.onSelect(n) }
    }
}

@Composable
private fun StepButton(glyph: String, desc: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick, Modifier.semantics { contentDescription = desc }, enabled = enabled) {
        Text(glyph, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.detailCards(rs: ReviewState, moves: List<String>) {
    val g = rs.game
    item { ReviewCard(rs, moves) }
    item { ResultCard(g) }
    item {
        InfoCard {
            Text(g.openingFamily, style = MaterialTheme.typography.titleLarge)
            if (g.opening != g.openingFamily) Text(g.opening, style = MaterialTheme.typography.bodyMedium)
            g.eco?.let { Text("ECO $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
    item {
        InfoCard {
            Text("Moves", style = MaterialTheme.typography.titleMedium)
            val byPly = rs.review?.analysis.orEmpty().associateBy { it.ply }
            val labels = moves.indices.map { i -> byPly[i]?.classification?.let { Classification.valueOf(it) } }
            MoveList(moves, selected = rs.cur - 1, labels = labels, onSelect = { rs.onSelect(it + 1) })
        }
    }
}

@Composable
private fun ReviewCard(rs: ReviewState, moves: List<String>) {
    val review = rs.review ?: return
    if (rs.plies.isEmpty()) {
        InfoCard {
            Text("Review", style = MaterialTheme.typography.titleMedium)
            Text("This game's moves could not be replayed, so it cannot be stepped through or analysed.", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    val total = rs.plies.size + 1
    val rows = review.analysis
    val byPly = remember(rows) { rows.associateBy { it.ply } }
    val complete = rows.size >= total && rows.firstOrNull()?.classification != null
    InfoCard {
        Text("Review", style = MaterialTheme.typography.titleMedium)
        if (rows.isNotEmpty()) EvalGraph(remember(rows, total) { winSeries(rows, total) }, rs.cur, rs.onSelect)
        MoveVerdict(byPly[rs.cur - 1], byPly[rs.cur], moves.getOrNull(rs.cur - 1))
        byPly[rs.cur]?.let { row ->
            val line = remember(row) { bestLine(row.fen, row.pv) }
            if (line.isNotEmpty()) {
                val who = if (row.fen.split(' ').getOrNull(1) == "b") "Black" else "White"
                Text("Best line from here", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("$who to move: $line", style = MaterialTheme.typography.bodyMedium.merge(Numeric))
            }
        }
        when {
            !review.standardRules -> {
                Button({}, enabled = false) { Text("Analyse game") }
                Text("Only standard chess games can be analysed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            review.running -> {
                LinearProgressIndicator(progress = { (rows.size.toFloat() / total).coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
                Text("Analysing, ${rows.size} of $total positions", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            !complete -> {
                review.error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
                Button(rs.onAnalyse) { Text(if (review.error != null) "Retry" else "Analyse game") }
            }
        }
    }
}

/** What was played at the selected move and, when it was weak, what the engine preferred; [before]/[after] are the rows around it. */
@Composable
private fun MoveVerdict(before: PlyAnalysisEntity?, after: PlyAnalysisEntity?, played: String?) {
    val c = before?.classification?.let { Classification.valueOf(it) } ?: return
    val whiteMoved = before.fen.split(' ').getOrNull(1) != "b"
    val better = remember(before) { before.bestMove?.let { bestLine(before.fen, it, 1).ifEmpty { null } } }
    val text = verdictText(before.san ?: played ?: "", c, better)
    val colour = classificationColour(c)
    Text(text, style = MaterialTheme.typography.titleSmall, color = colour)
    if (after != null && c != Classification.BEST && c != Classification.GOOD) {
        val a = evalText(before.cp, before.mate, whiteMoved, whiteMoved)
        val b = evalText(after.cp, after.mate, whiteMoved, !whiteMoved)
        Text("Eval $a \u2192 $b", style = MaterialTheme.typography.bodyMedium.merge(Numeric), color = colour)
    }
}

/** The stored engine line as SAN, at most [max] moves; empty if it cannot be converted. */
internal fun bestLine(fen: String, pv: String, max: Int = 6): String = try {
    var pos = Position.fromFen(fen)
    pv.split(' ').filter { it.isNotEmpty() }.take(max).map { u -> pos.uciToSan(u).also { pos = pos.play(u) } }.joinToString(" ")
} catch (_: IllegalArgumentException) { "" }

private fun Side.other() = if (this == Side.White) Side.Black else Side.White

@Composable
private fun PlayerStrip(side: Side, name: String, rating: Int, accuracy: Double?) {
    val desc = "${side.label()}: $name, rating $rating" + (accuracy?.let { ", accuracy ${formatAccuracy(it)}" } ?: "")
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = desc },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        SideDot(side)
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Text("$rating", style = MaterialTheme.typography.bodyMedium.merge(Numeric))
        if (accuracy != null) {
            Text(formatAccuracy(accuracy), style = MaterialTheme.typography.bodyMedium.merge(Numeric), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ResultCard(g: MyGame) {
    val headline = when (g.outcome) {
        Outcome.Win -> "You won"
        Outcome.Loss -> "You lost"
        Outcome.Draw -> "Draw"
    } + " by ${g.endReason.label().lowercase()}"
    val change = formatDelta(g.ratingChange)
    val meta = listOfNotNull(
        formatDate(g.endTime), "${g.timeControlLabel} ${g.timeClass}",
        if (g.entity.rated) "Rated" else "Casual",
        change.ifEmpty { null }?.let { "$it rating" },
    ).joinToString(" · ")
    InfoCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            ResultBadge(g.outcome)
            Column {
                Text(headline, style = MaterialTheme.typography.titleLarge)
                g.termination?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        Text(meta, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun InfoCard(content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.fillMaxWidth().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) { content() }
    }
}
