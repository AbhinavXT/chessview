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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.Dp
import com.abhinavxt.chessview.data.analysis.explain
import com.abhinavxt.chessview.data.analysis.summarise
import com.abhinavxt.chessview.ui.components.EngineLine
import com.abhinavxt.chessview.ui.components.EvalBar
import com.abhinavxt.chessview.ui.components.EvalBarWidth
import com.abhinavxt.chessview.ui.components.MoveStrip
import com.abhinavxt.chessview.ui.components.labelGlyph
import com.abhinavxt.chessview.ui.screens.review.AnalyseCard
import com.abhinavxt.chessview.ui.screens.review.ArrowKind
import com.abhinavxt.chessview.ui.screens.review.LinesPanel
import com.abhinavxt.chessview.ui.screens.review.MoveCard
import com.abhinavxt.chessview.ui.screens.review.ReviewCard
import com.abhinavxt.chessview.ui.screens.review.SummaryCard
import com.abhinavxt.chessview.ui.screens.review.analysisMode
import com.abhinavxt.chessview.ui.screens.review.arrowsFor
import com.abhinavxt.chessview.ui.screens.review.runProgress
import com.abhinavxt.chessview.ui.screens.review.moveLabel
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import com.abhinavxt.chessview.chess.sqIndex
import com.abhinavxt.chessview.data.analysis.Classification
import com.abhinavxt.chessview.data.analysis.parseClassification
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
import com.abhinavxt.chessview.ui.components.winSeries
import com.abhinavxt.chessview.ui.components.bestLine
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.style.TextAlign
import com.abhinavxt.chessview.data.analysis.BookExit
import com.abhinavxt.chessview.data.analysis.bookExit
import com.abhinavxt.chessview.data.analysis.gamesInOpening
import com.abhinavxt.chessview.ui.screens.review.bookLine
import com.abhinavxt.chessview.data.insights.moveSpent
import com.abhinavxt.chessview.ui.screens.review.KeyFilter
import com.abhinavxt.chessview.ui.screens.review.className
import com.abhinavxt.chessview.ui.screens.review.indexInClass
import com.abhinavxt.chessview.ui.screens.review.keyMoments
import com.abhinavxt.chessview.ui.screens.review.nextKey
import com.abhinavxt.chessview.ui.screens.review.nextOfClass
import com.abhinavxt.chessview.ui.theme.AppSettings

@Composable
fun GameDetailScreen(vm: GamesViewModel, settings: AppSettings, url: String, initialPly: Int?, onBack: () -> Unit) {
    val insights by vm.insights.collectAsStateWithLifecycle()
    val g = insights?.byUrl?.get(url)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Scaffold(
        topBar = {
            BackTopBar(g?.let { "vs ${it.opponent}" } ?: "Game", onBack) {
                if (g != null) {
                    IconButton(onClick = { openOnChessCom(context, g.url) }) {
                        Icon(painterResource(R.drawable.ic_open_in_new), "Open on chess.com")
                    }
                    IconButton(onClick = { scope.launch { vm.pgn(g.url)?.let { sharePgn(context, g, it) } } }) {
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
                val pgn by produceState<String?>(null, g.url) { value = vm.pgn(g.url) }
                val moves = remember(pgn) { pgn?.let { PgnParser.parse(it).sanMoves }.orEmpty() }
                val review by remember(url) { vm.review(url) }.collectAsStateWithLifecycle(null)
                GameDetail(g, moves, pgn, review, initialPly, { deep -> vm.analyse(url, deep) }, vm, settings, Modifier.padding(padding))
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

private fun sharePgn(context: Context, g: MyGame, pgn: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, pgn)
        .putExtra(Intent.EXTRA_SUBJECT, "${g.entity.whiteUsername} vs ${g.entity.blackUsername}, ${formatDate(g.endTime)}")
    try {
        context.startActivity(Intent.createChooser(send, "Share PGN"))
    } catch (_: ActivityNotFoundException) {
    }
}

/** What the board, controls and cards need; [cur] is the position index 0..plies.size. */
private class ReviewState(
    val game: MyGame, val review: Review?, val cur: Int, val onSelect: (Int) -> Unit, val onAnalyse: (Boolean) -> Unit,
) {
    val plies get() = review?.plies.orEmpty()
    val rows get() = review?.analysis.orEmpty()
    val total get() = plies.size + 1
    val fen get() = when {
        plies.isEmpty() -> game.entity.finalFen
        cur < plies.size -> plies[cur].fenBefore
        else -> plies.last().fenAfter
    }
    val highlight get() = plies.getOrNull(cur - 1)?.uci?.takeIf { it.length >= 4 }?.let { sqIndex(it.substring(0, 2)) to sqIndex(it.substring(2, 4)) }
}

@Composable
private fun GameDetail(g: MyGame, moves: List<String>, pgn: String?, review: Review?, initialPly: Int?, onAnalyse: (Boolean) -> Unit, vm: GamesViewModel, settings: AppSettings, modifier: Modifier) {
    val me = if (g.side == Side.White) g.entity.whiteUsername else g.entity.blackUsername
    var sel by rememberSaveable(g.url) { mutableStateOf(initialPly) } // null = final position
    val n = review?.plies?.size ?: 0
    val rs = ReviewState(g, review, (sel ?: n).coerceIn(0, n), { sel = it.coerceIn(0, n) }, onAnalyse)
    val byPly = remember(rs.rows) { rs.rows.associateBy { it.ply } }
    val summary = remember(rs.rows) { summarise(rs.rows) }
    val labels = remember(rs.rows, n) { (0 until n).map { i -> byPly[i]?.classification?.let { parseClassification(it) } } }
    val row = byPly[rs.cur]
    val sans = moves.ifEmpty { rs.plies.map { it.san } }
    val spent = remember(pgn) { pgn?.let { moveSpent(it, g.entity.timeControl) }.orEmpty() }
    val insights by vm.insights.collectAsStateWithLifecycle()
    val bookInfo by produceState<Pair<BookExit, String>?>(null, rs.plies, insights, sans) {
        val fens = listOfNotNull(rs.plies.firstOrNull()?.fenBefore) + rs.plies.map { it.fenAfter }
        value = withContext(Dispatchers.Default) {
            vm.openingBook()?.let { bk -> bookExit(fens, bk)?.let { e ->
                val count = e.name?.let { gamesInOpening(it, insights?.games?.map { m -> m.opening }.orEmpty()) } ?: 0
                e to bookLine(e.ply, sans.getOrNull(e.ply - 1) ?: "", e.name, count)
            } }
        }
    }
    val exit = bookInfo?.first
    val bookText = bookInfo?.second
    val keyFilter by settings.keyFilter.collectAsStateWithLifecycle()
    val filter = KeyFilter.entries.firstOrNull { it.name == keyFilter } ?: KeyFilter.Me
    val keys = remember(labels, g.side, filter, exit) { keyMoments(labels, g.side == Side.White, filter, exit?.ply) }
    var note by remember(g.url) { mutableStateOf<Triple<Classification, Boolean, Int>?>(null) }
    val noteText = note?.takeIf { it.third == rs.cur }?.let { (c, w, p) -> indexInClass(labels, w, c, p)?.let { "${className(c)} ${it.first} of ${it.second}" } }
    val onClass: (Classification, Boolean) -> Unit = { c, w -> nextOfClass(labels, w, c, rs.cur)?.let { rs.onSelect(it); note = Triple(c, w, it) } }
    val lastClass = labels.getOrNull(rs.cur - 1)

    // Live engine lines for the position on the board; the stored row is shown until the search returns.
    val linesState by vm.linesState.collectAsStateWithLifecycle()
    val showLines by vm.showLines.collectAsStateWithLifecycle()
    DisposableEffect(Unit) { onDispose { vm.cancelLines() } }
    LaunchedEffect(rs.fen, row?.pv, g.entity.id, rs.plies.isNotEmpty()) {
        if (rs.plies.isEmpty()) return@LaunchedEffect
        val seed = row?.takeIf { it.pv.isNotEmpty() }?.let {
            EngineLine(evalText(it.cp, it.mate, true, it.fen.split(' ').getOrNull(1) != "b"), bestLine(it.fen, it.pv, 8))
        }
        vm.requestLines(rs.fen, seed, g.entity.id)
    }

    val explanation = remember(byPly, rs.cur, lastClass) {
        val b = byPly[rs.cur - 1]; val a = byPly[rs.cur]
        if (b == null || a == null) null else runCatching { explain(b, a, lastClass) }.getOrNull()
    }
    val green = classificationColour(Classification.BEST)
    val red = classificationColour(Classification.BLUNDER)
    val arrows = arrowsFor(rs.plies.getOrNull(rs.cur - 1)?.uci, byPly[rs.cur - 1]?.bestMove, row?.bestMove, lastClass)
        .map { it.first to if (it.second == ArrowKind.Played) red else green }
    val whiteToMove = rs.fen.split(' ').getOrNull(1) != "b"
    val flipped = g.side == Side.Black
    val myAcc = summary?.let { if (g.side == Side.White) it.white.accuracy else it.black.accuracy } ?: g.myAccuracy
    val oppAcc = summary?.let { if (g.side == Side.White) it.black.accuracy else it.white.accuracy } ?: g.opponentAccuracy

    @Composable fun board(side: Dp) {
        Row(Modifier.height(side), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            EvalBar(row?.cp, row?.mate, whiteToMove, flipped, Modifier.width(EvalBarWidth).fillMaxHeight())
            ChessBoard(rs.fen, flipped, Modifier.size(side), rs.highlight, arrows = arrows)
        }
    }
    val analyseItem: LazyListScope.() -> Unit = {
        item {
            val r = review
            AnalyseCard(
                standardRules = r?.standardRules ?: true, running = r?.running == true, done = if (r?.running == true) runProgress(rs.rows, rs.plies.size) else rs.rows.size, total = rs.total,
                complete = summary != null, started = rs.rows.isNotEmpty(),
                mode = remember(rs.rows) { analysisMode(rs.rows.map { it.depth }) }, error = r?.error, onAnalyse = onAnalyse,
            )
        }
    }
    val cards: LazyListScope.(Boolean) -> Unit = { landscape ->
        item { MoveCard(rs.cur - 1, sans.getOrNull(rs.cur - 1), byPly[rs.cur - 1], row, explanation, rs.rows.isNotEmpty(), spent.getOrNull(rs.cur - 1), bookText.takeIf { exit?.ply == rs.cur }) }
        if (summary == null) analyseItem() // not yet analysed: the call to action comes before the live lines
        if (rs.plies.isNotEmpty()) item { LinesPanel(linesState, showLines) { vm.setShowLines(!showLines) } }
        if (rs.rows.isNotEmpty()) item {
            ReviewCard {
                Text("Evaluation", style = MaterialTheme.typography.titleMedium)
                EvalGraph(remember(rs.rows) { winSeries(rs.rows, rs.total) }, rs.cur, rs.onSelect, labels = labels)
            }
        }
        if (landscape && sans.isNotEmpty()) item {
            ReviewCard {
                Text("Moves", style = MaterialTheme.typography.titleMedium)
                val state = rememberLazyListState()
                MoveList(sans, Modifier.fillMaxWidth().height(200.dp), rs.cur - 1, labels, { rs.onSelect(it + 1) }, state)
            }
        }
        summary?.let { s ->
            item {
                val turning = s.turningPoints.map { i -> (i + 1) to (moveLabel(i, sans.getOrNull(i) ?: "") + (labelGlyph(labels.getOrNull(i))?.let { " $it" } ?: "")) }
                SummaryCard(s, g.side == Side.White, turning, bookText, rs.onSelect, onClass)
            }
        }
        if (summary != null) analyseItem()
        if (rs.plies.isEmpty() && review != null) item {
            ReviewCard { Text("This game's moves could not be replayed, so it cannot be stepped through or analysed.", style = MaterialTheme.typography.bodyMedium) }
        }
        item {
            ReviewCard {
                Text(g.openingFamily, style = MaterialTheme.typography.titleLarge)
                if (g.opening != g.openingFamily) Text(g.opening, style = MaterialTheme.typography.bodyMedium)
                g.eco?.let { Text("ECO $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        item { ResultCard(g) }
    }
    val pad = PaddingValues(Spacing.l)
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            // Landscape: the board takes the full height on the left; everything else scrolls on the right.
            val side = (maxHeight - Spacing.m * 2).coerceIn(120.dp, maxWidth / 2)
            Row(Modifier.fillMaxSize().padding(horizontal = Spacing.m), horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Box(Modifier.fillMaxHeight().padding(vertical = Spacing.m), Alignment.Center) { board(side) }
                Column(Modifier.weight(1f).fillMaxHeight().padding(top = Spacing.s)) {
                    PlayerStrip(g.side.other(), g.opponent, g.opponentRating, oppAcc)
                    PlayerStrip(g.side, me, g.myRating, myAcc)
                    StepControls(rs, keys, filter, settings::setKeyFilter, noteText)
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) { cards(true) }
                }
            }
        } else {
            // Portrait: board, strip and controls stay put; the cards scroll underneath.
            val side = (maxWidth - EvalBarWidth - Spacing.s - Spacing.l * 2).coerceAtMost(maxHeight * 0.5f)
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.padding(horizontal = Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    PlayerStrip(g.side.other(), g.opponent, g.opponentRating, oppAcc)
                    Box(Modifier.fillMaxWidth(), Alignment.Center) { board(side) }
                    PlayerStrip(g.side, me, g.myRating, myAcc)
                }
                if (sans.isNotEmpty()) MoveStrip(sans, rs.cur - 1, Modifier.padding(vertical = Spacing.xs), labels) { rs.onSelect(it + 1) }
                StepControls(rs, keys, filter, settings::setKeyFilter, noteText)
                LazyColumn(Modifier.weight(1f), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(Spacing.m)) { cards(false) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StepControls(rs: ReviewState, keys: List<Int>, filter: KeyFilter, onFilter: (String) -> Unit, note: String?) {
    val n = rs.plies.size
    if (n == 0) return
    note?.let { Text(it, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
    val prevKey = nextKey(keys, rs.cur, -1); val nextKey = nextKey(keys, rs.cur, 1)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        StepButton("\u23EE", "First move", rs.cur > 0) { rs.onSelect(0) }
        StepButton("\u2605\u25C0", "Previous key moment", prevKey != null) { prevKey?.let(rs.onSelect) }
        StepButton("\u25C0", "Previous move", rs.cur > 0) { rs.onSelect(rs.cur - 1) }
        StepButton("\u25B6", "Next move", rs.cur < n) { rs.onSelect(rs.cur + 1) }
        StepButton("\u25B6\u2605", "Next key moment", nextKey != null) { nextKey?.let(rs.onSelect) }
        StepButton("\u23ED", "Last move", rs.cur < n) { rs.onSelect(n) }
    }
    if (rs.rows.isNotEmpty()) SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = Spacing.l)) {
        KeyFilter.entries.forEachIndexed { i, f ->
            SegmentedButton(filter == f, { onFilter(f.name) }, modifier = Modifier.heightIn(min = 48.dp), shape = SegmentedButtonDefaults.itemShape(i, KeyFilter.entries.size), icon = {}, label = { Text(f.name, maxLines = 1) })
        }
    }
}

@Composable
private fun StepButton(glyph: String, desc: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick, Modifier.semantics { contentDescription = desc }, enabled = enabled) {
        Text(glyph, Modifier.clearAndSetSemantics {}, style = if (glyph.length > 1) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleLarge, maxLines = 1, softWrap = false)
    }
}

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
    ReviewCard {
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


