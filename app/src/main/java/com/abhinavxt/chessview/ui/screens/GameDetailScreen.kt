package com.abhinavxt.chessview.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import com.abhinavxt.chessview.chess.Position
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.saveable.Saver
import com.abhinavxt.chessview.chess.LineSource
import com.abhinavxt.chessview.chess.Variation
import com.abhinavxt.chessview.chess.engineVariation
import com.abhinavxt.chessview.data.analysis.RetryVerdict
import com.abhinavxt.chessview.data.analysis.TRY_MIN_DEPTH
import com.abhinavxt.chessview.data.analysis.TryRating
import com.abhinavxt.chessview.data.analysis.isFlaw
import com.abhinavxt.chessview.data.analysis.judgeRetry
import com.abhinavxt.chessview.data.analysis.rateTry
import com.abhinavxt.chessview.ui.components.rememberBoardInput
import com.abhinavxt.chessview.ui.screens.review.RetryCard
import com.abhinavxt.chessview.ui.screens.review.TryCard
import com.abhinavxt.chessview.ui.screens.review.VariationBar
import com.abhinavxt.chessview.ui.screens.review.decodeVariation
import com.abhinavxt.chessview.ui.screens.review.encode
import com.abhinavxt.chessview.ui.screens.review.lineVariation
import com.abhinavxt.chessview.ui.screens.review.retryText
import com.abhinavxt.chessview.ui.screens.review.reviewMove
import com.abhinavxt.chessview.ui.screens.review.scoreChangeText
import com.abhinavxt.chessview.ui.screens.review.variationTitle
import com.abhinavxt.chessview.ui.viewmodel.LinesUi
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
import com.abhinavxt.chessview.ui.screens.review.FocusCard
import com.abhinavxt.chessview.ui.screens.review.focusCardUi
import com.abhinavxt.chessview.ui.screens.review.analysisMode
import com.abhinavxt.chessview.ui.screens.review.arrowsFor
import com.abhinavxt.chessview.ui.screens.review.runProgress
import com.abhinavxt.chessview.ui.screens.review.moveLabel
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.FilterChip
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
import com.abhinavxt.chessview.data.insights.clockBefore
import com.abhinavxt.chessview.data.analysis.Insight
import com.abhinavxt.chessview.data.analysis.headline
import com.abhinavxt.chessview.data.analysis.insight
import com.abhinavxt.chessview.ui.screens.review.KeyFilter
import com.abhinavxt.chessview.ui.screens.review.className
import com.abhinavxt.chessview.ui.screens.review.RETRYABLE
import com.abhinavxt.chessview.ui.screens.review.guessStop
import com.abhinavxt.chessview.ui.screens.review.isMyRetryable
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
    val highlight get() = plies.getOrNull(cur - 1)?.uci?.let(::squaresOf)
    fun fenAt(i: Int) = plies.getOrNull(i)?.fenBefore ?: plies.lastOrNull()?.fenAfter ?: game.entity.finalFen
}

private fun squaresOf(uci: String): Pair<Int, Int>? = uci.takeIf { it.length >= 4 }?.let { sqIndex(it.substring(0, 2)) to sqIndex(it.substring(2, 4)) }

/** The variation is UI state only: it survives rotation and is never saved. */
private val VariationSaver = Saver<Variation?, String>(save = { it.encode() }, restore = { decodeVariation(it) })

@Composable
private fun GameDetail(g: MyGame, moves: List<String>, pgn: String?, review: Review?, initialPly: Int?, onAnalyse: (Boolean) -> Unit, vm: GamesViewModel, settings: AppSettings, modifier: Modifier) {
    val me = if (g.side == Side.White) g.entity.whiteUsername else g.entity.blackUsername
    var sel by rememberSaveable(g.url) { mutableStateOf(initialPly) } // null = final position
    val n = review?.plies?.size ?: 0
    var variation by rememberSaveable(g.url, stateSaver = VariationSaver) { mutableStateOf<Variation?>(null) }
    var retryBase by rememberSaveable(g.url) { mutableStateOf<Int?>(null) } // set while a Retry is open
    var guessed by rememberSaveable(g.url) { mutableStateOf(emptySet<Int>()) } // positions already guessed (or skipped)
    var guessAt by rememberSaveable(g.url) { mutableStateOf<Int?>(null) } // the position the guess prompt stopped at
    val guessOn by settings.guessFirst.collectAsStateWithLifecycle()
    val focusData by remember(me) { vm.focusData(me) }.collectAsStateWithLifecycle(null)
    // Any main-line choice (strip, list, graph, steps, key moments) leaves the side line.
    val rs = ReviewState(g, review, (sel ?: n).coerceIn(0, n), { variation = null; retryBase = null; sel = it.coerceIn(0, n) }, onAnalyse)
    val v = variation
    BackHandler(enabled = v != null || retryBase != null) { variation = null; retryBase = null }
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
    // Next move / Next key moment: stop before my own flaw that the step would reveal and open the retry there. Direct jumps never come through here.
    val stepTo: (Int) -> Unit = { t ->
        val p = if (guessOn) guessStop(rs.cur, t + 1, { i -> isMyRetryable(i, g.side == Side.White, labels.getOrNull(i)) }, guessed) else null
        if (p == null) rs.onSelect(t) else { rs.onSelect(p); retryBase = p; guessAt = p; guessed = guessed + p }
    }

    // Live engine lines for the position on the board; the stored row is shown until the search returns.
    val linesState by vm.linesState.collectAsStateWithLifecycle()
    val showLines by vm.showLines.collectAsStateWithLifecycle()
    DisposableEffect(Unit) { onDispose { vm.cancelLines() } }
    val baseFen = v?.let { rs.fenAt(it.basePly) } ?: rs.fen
    val vFens = remember(v, baseFen) { v?.fens(baseFen).orEmpty() }
    val showFen = if (v == null) rs.fen else if (v.idx < 0) baseFen else vFens.getOrNull(v.idx) ?: baseFen
    val retryWaiting = retryBase != null && v == null
    val stepNote = if (retryWaiting && guessAt == retryBase) "Your move: find a better move here." else noteText // visible without scrolling to the RetryCard
    val retryAtBase = retryBase != null && (v == null || v.idx < 0) // lines and eval here would give the answer away
    var linesFor by remember { mutableStateOf<String?>(null) } // the position the lines state belongs to
    LaunchedEffect(showFen, row?.pv, g.entity.id, rs.plies.isNotEmpty(), v != null, retryAtBase) {
        if (rs.plies.isEmpty()) return@LaunchedEffect
        if (retryAtBase) { vm.cancelLines(); linesFor = null; return@LaunchedEffect } // do not give the answer away
        if (v != null) { vm.requestLines(showFen, null, g.entity.id, live = true); linesFor = showFen; return@LaunchedEffect }
        val seed = row?.takeIf { it.pv.isNotEmpty() }?.let {
            EngineLine(evalText(it.cp, it.mate, true, it.fen.split(' ').getOrNull(1) != "b"), bestLine(it.fen, it.pv, 8))
        }
        vm.requestLines(rs.fen, seed, g.entity.id)
        linesFor = rs.fen
    }
    val ready = (linesState as? LinesUi.Ready)?.takeIf { linesFor == showFen }
    var evalHold by remember(v?.basePly, v?.source) { mutableStateOf<Pair<Int?, Int?>?>(null) } // a new line starts without the old line's eval
    val shownLines = if (linesFor == showFen) linesState else LinesUi.Idle
    LaunchedEffect(ready) { if (v != null) ready?.let { evalHold = it.cp to it.mate } }

    // Rating of the move at index [i] of the open variation; the last move uses the live search, earlier ones the cached final score.
    fun fenBeforeMove(i: Int) = if (i == 0) baseFen else vFens.getOrNull(i - 1)
    fun afterScore(i: Int): Pair<Int?, Int?>? =
        if (i == v?.idx) ready?.let { it.cp to it.mate } else vFens.getOrNull(i)?.let { vm.scoreOf(it) }
    fun rate(i: Int): TryRating? {
        val vv = v ?: return null
        val before = fenBeforeMove(i) ?: return null
        val baseRow = if (i == 0) byPly[vv.basePly] else null
        val score = vm.scoreOf(before) ?: baseRow?.takeIf { it.cp != null || it.mate != null }?.let { it.cp to it.mate }
        val live = ready.takeIf { i == vv.idx }
        val mated = vFens.getOrNull(i)?.let { f -> runCatching { Position.fromFen(f).let { it.legalMoves().isEmpty() && it.isCheck() } }.getOrDefault(false) } == true
        if (mated) return rateTry(before, score, null, vv.ucis[i], null to 0, TRY_MIN_DEPTH, true) // mate 0: the side to move is mated
        return rateTry(before, score, baseRow?.bestMove ?: vm.bestOf(before), vv.ucis[i], afterScore(i), live?.depth ?: TRY_MIN_DEPTH,
            if (live != null) !live.searching && live.note == null else true)
    }
    val context = LocalContext.current
    fun open(base: Int, line: Variation?) {
        if (line == null) { Toast.makeText(context, "No line available for this position", Toast.LENGTH_SHORT).show(); return }
        retryBase = null; guessed = guessed + base; sel = base; variation = line
    }
    fun pvOf(r: com.abhinavxt.chessview.data.database.PlyAnalysisEntity?) = r?.let { it.pv.split(' ').filter { u -> u.isNotEmpty() }.ifEmpty { listOfNotNull(it.bestMove) } }.orEmpty()
    val onBoardMove: (String) -> Unit = { uci ->
        val (ply, line) = reviewMove(rs.plies, rs.cur, variation, retryBase != null, uci)
        if (ply != null) rs.onSelect(ply) else variation = line
    }
    val input = rememberBoardInput(showFen, rs.plies.isNotEmpty(), onBoardMove)

    val explanation = remember(byPly, rs.cur, lastClass) {
        val b = byPly[rs.cur - 1]; val a = byPly[rs.cur]
        if (b == null || a == null) null else runCatching { explain(b, a, lastClass) }.getOrNull()
    }
    // Mine only (the lines say "your move"); off the main thread because threats() plays out every reply.
    val myFlaw = lastClass?.isFlaw == true && (rs.cur - 1) % 2 == 0 == (g.side == Side.White)
    val insight by produceState<Insight?>(null, byPly, rs.cur, lastClass, pgn, myFlaw) {
        val b = byPly[rs.cur - 1]; val a = byPly[rs.cur]
        value = if (!myFlaw || b == null || a == null) null else withContext(Dispatchers.Default) {
            val clock = pgn?.let { clockBefore(it, g.entity.timeControl).getOrNull(rs.cur - 1) }
            val base = g.entity.timeControl.takeIf { !it.startsWith("1/") }?.substringBefore('+')?.toIntOrNull()
            insight(byPly[rs.cur - 2], b, a, lastClass, spent.getOrNull(rs.cur - 1), clock, base)
        }
    }
    val marks = remember(insight, v != null || retryWaiting) {
        if (v != null || retryWaiting) emptySet() else insight?.marks.orEmpty().map(::sqIndex).toSet()
    }
    val green = classificationColour(Classification.BEST)
    val red = classificationColour(Classification.BLUNDER)
    val arrowPly = rs.plies.getOrNull(rs.cur - 1)?.uci
    val arrows = remember(v != null || retryWaiting, arrowPly, byPly, rs.cur, lastClass, green, red) {
        if (v != null || retryWaiting) emptyList() else arrowsFor(arrowPly, byPly[rs.cur - 1]?.bestMove, row?.bestMove, lastClass)
            .map { it.first to if (it.second == ArrowKind.Played) red else green }
    }
    val whiteToMove = showFen.split(' ').getOrNull(1) != "b"
    val flipped = g.side == Side.Black
    val myAcc = summary?.let { if (g.side == Side.White) it.white.accuracy else it.black.accuracy } ?: g.myAccuracy
    val oppAcc = summary?.let { if (g.side == Side.White) it.black.accuracy else it.white.accuracy } ?: g.opponentAccuracy

    val boardHighlight = if (v == null) rs.highlight else v.ucis.getOrNull(v.idx)?.let(::squaresOf)
    @Composable fun board(side: Dp) {
        Row(Modifier.height(side), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            val live = v != null && !retryAtBase
            val bar = if (live) ready?.let { it.cp to it.mate } ?: evalHold ?: (row?.cp to row?.mate) else row?.cp to row?.mate
            EvalBar(bar.first, bar.second, whiteToMove, flipped, Modifier.width(EvalBarWidth).fillMaxHeight())
            ChessBoard(showFen, flipped, Modifier.size(side), boardHighlight, selected = input.selected, targets = input.targets, marks = marks, onSquareTap = input.onTap, arrows = arrows)
        }
    }
    val analyseItem: LazyListScope.() -> Unit = {
        item {
            val r = review
            AnalyseCard(
                standardRules = r?.standardRules ?: true, running = r?.running == true, done = if (r?.running == true) runProgress(rs.rows, rs.plies.size) else rs.rows.size, total = rs.total,
                complete = summary != null, started = rs.rows.isNotEmpty(),
                mode = remember(rs.rows) { analysisMode(rs.rows.map { it.depth }) }, error = r?.error, onAnalyse = onAnalyse, onCancel = { vm.cancelAnalysis(g.url) },
            )
        }
    }
    val vSans = remember(v, baseFen) { v?.sans(baseFen).orEmpty() }
    val onVariationStep: (Int) -> Unit = { d ->
        val cv = variation
        if (cv != null) { if (d < 0 && cv.idx < 0) { variation = null; retryBase = null } else variation = cv.step(d) }
    }
    val cards: LazyListScope.(Boolean) -> Unit = { landscape ->
        val fd = focusData
        if (fd != null && rs.plies.isNotEmpty()) item {
            val mineSide = { i: Int -> i % 2 == 0 == (g.side == Side.White) }
            val ui = remember(fd, g.entity.id, summary != null, sans, labels) {
                focusCardUi(g.entity.id, fd.focus, fd.results, summary != null, { moveLabel(it, sans.getOrNull(it) ?: "") }, { isMyRetryable(it, g.side == Side.White, labels.getOrNull(it)) })
            }
            if (ui != null) FocusCard(ui, rs.onSelect) { ply -> rs.onSelect(ply); retryBase = ply; guessAt = null }
        }
        val prevRow = byPly[rs.cur - 1]
        val flaw = lastClass?.isFlaw == true && prevRow != null
        val mine = (rs.cur - 1) % 2 == 0 == (g.side == Side.White)
        if (v != null) {
            val from = if (v.basePly > 0) moveLabel(v.basePly - 1, sans.getOrNull(v.basePly - 1) ?: "") else null
            item { VariationBar(variationTitle(v, from)) { val b = v.basePly; rs.onSelect(b) } }
            val first = v.ucis.firstOrNull()
            if (retryBase != null && first != null) item {
                val rr = byPly[v.basePly]
                val rating = rate(0)
                val verdict = rr?.let { judgeRetry(it, first, rating) }
                val triedSan = vSans.firstOrNull() ?: first
                val afterFirst = afterScore(0)
                val white = baseFen.split(' ').getOrNull(1) != "b"
                val score = afterFirst?.let { evalText(it.first, it.second, white, !white) }
                val reply = if (v.idx == 0) ready?.lines?.firstOrNull()?.san?.split(' ')?.firstOrNull() else null
                val bestSan = rr?.bestMove?.let { bestLine(baseFen, it, 1) }?.ifEmpty { null }
                val text = when {
                    verdict != null -> retryText(verdict, bestSan, triedSan, score, reply)
                    v.idx > 0 && afterFirst == null -> "Step back to your first move to see its rating."
                    linesState is LinesUi.Off -> "Turn on engine lines to judge your move."
                    linesState is LinesUi.Error -> (linesState as LinesUi.Error).message
                    else -> retryText(null, null, triedSan, null, null)
                }
                RetryCard(
                    "Find a better move than ${moveLabel(v.basePly, sans.getOrNull(v.basePly) ?: "")}${labelGlyph(labels.getOrNull(v.basePly)) ?: ""}", text,
                    verdict == RetryVerdict.BEST || verdict == RetryVerdict.GOOD_TOO, announce = verdict != null,
                    onTryAgain = { variation = null },
                    onShowBest = { open(v.basePly, rr?.let { engineVariation(v.basePly, baseFen, pvOf(it), LineSource.ENGINE_BEST) }) },
                    onBack = { rs.onSelect(v.basePly + 1) },
                )
            } else if (v.source == LineSource.USER && v.idx >= 0) item {
                val i = v.idx
                val rating = rate(i)
                val before = fenBeforeMove(i)
                val white = before?.split(' ')?.getOrNull(1) != "b"
                val row0 = if (i == 0) byPly[v.basePly] else null
                val status = when {
                    ready?.note != null -> ready.note
                    linesState is LinesUi.Off -> "Turn on engine lines to rate your moves."
                    before != null && vm.scoreOf(before) == null && row0 == null -> "Rating needs the engine's view of the position before; step back once."
                    rating?.provisional == true -> "Checking… depth ${ready?.depth ?: 0}"
                    else -> "Checking…"
                }
                val change = before?.let { b ->
                    val bs = vm.scoreOf(b) ?: row0?.let { it.cp to it.mate }; val a = afterScore(i)
                    if (bs != null && a != null) scoreChangeText(bs.first, bs.second, a.first, a.second, white) else null
                }
                val best = row0?.bestMove?.takeIf { rating != null && !rating.provisional && rating.cls != Classification.BEST && it != v.ucis[i] }
                TryCard(
                    moveLabel(v.basePly + i, vSans.getOrNull(i) ?: v.ucis[i]), rating, status, change,
                    best?.let { "Best here was ${bestLine(baseFen, it, 1)} (${evalText(row0.cp, row0.mate, white, white)})" },
                    best?.let { b -> { variation = v.copy(idx = -1).play(b, baseFen) } },
                )
            }
        } else if (retryWaiting) {
            item {
                val b = retryBase ?: 0
                RetryCard(
                    guessAt.takeIf { it == b }?.let { (if (labels.getOrNull(b) == Classification.MISS) "You missed a chance here." else "You played a ${labels.getOrNull(b)?.let(::className)?.lowercase() ?: "weak move"} here.") + " Find a better move." }
                        ?: "Find a better move than ${moveLabel(b, sans.getOrNull(b) ?: "")}${labelGlyph(labels.getOrNull(b)) ?: ""}", null, false, false, null,
                    onShowBest = { open(b, engineVariation(b, rs.fen, pvOf(byPly[b]), LineSource.ENGINE_BEST)) }, onBack = { rs.onSelect(b + 1) },
                )
            }
        } else item {
            MoveCard(
                rs.cur - 1, sans.getOrNull(rs.cur - 1), byPly[rs.cur - 1], row, explanation, rs.rows.isNotEmpty(), spent.getOrNull(rs.cur - 1), bookText.takeIf { exit?.ply == rs.cur }, insight,
                onShowBest = { open(rs.cur - 1, engineVariation(rs.cur - 1, rs.fenAt(rs.cur - 1), pvOf(prevRow), LineSource.ENGINE_BEST)) }.takeIf { flaw && pvOf(prevRow).isNotEmpty() },
                onAllowed = { open(rs.cur, engineVariation(rs.cur, rs.fen, pvOf(row), LineSource.ENGINE_REFUTATION)) }.takeIf { flaw && pvOf(row).isNotEmpty() },
                onRetry = { rs.onSelect(rs.cur - 1); retryBase = rs.cur - 1; guessAt = null }.takeIf { flaw && mine && lastClass in RETRYABLE },
            )
        }
        if (summary == null) analyseItem() // not yet analysed: the call to action comes before the live lines
        if (rs.plies.isNotEmpty() && !(retryAtBase && showLines)) item {
            LinesPanel(
                shownLines, showLines, { vm.setShowLines(!showLines) },
                onLine = { i -> ready?.lines?.getOrNull(i)?.pv?.let { pv -> lineVariation(v, rs.cur, baseFen, pv)?.let { line -> variation = line } } },
                onDeeper = vm::deeper, onStop = vm::stopSearch,
            )
        }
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
                val turning = remember(byPly, s.turningPoints, labels, sans) { s.turningPoints.map { i ->
                    Triple(i + 1, moveLabel(i, sans.getOrNull(i) ?: "") + (labelGlyph(labels.getOrNull(i))?.let { " $it" } ?: ""),
                        byPly[i]?.let { b -> byPly[i + 1]?.let { a -> headline(b, a, labels.getOrNull(i)) } })
                } }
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
                    StepControls(rs, keys, filter, settings::setKeyFilter, stepNote, v, onVariationStep, stepTo, guessOn, settings::setGuessFirst)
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
                StepControls(rs, keys, filter, settings::setKeyFilter, stepNote, v, onVariationStep, stepTo, guessOn, settings::setGuessFirst)
                LazyColumn(Modifier.weight(1f), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(Spacing.m)) { cards(false) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StepControls(rs: ReviewState, keys: List<Int>, filter: KeyFilter, onFilter: (String) -> Unit, note: String?, v: Variation?, onVariationStep: (Int) -> Unit, stepTo: (Int) -> Unit, guessOn: Boolean, onGuess: (Boolean) -> Unit) {
    val n = rs.plies.size
    if (n == 0) return
    note?.let { Text(it, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
    val prevKey = nextKey(keys, rs.cur, -1); val nextKey = nextKey(keys, rs.cur, 1)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        StepButton("\u23EE", "First move", rs.cur > 0) { rs.onSelect(0) }
        StepButton("\u2605\u25C0", "Previous key moment", prevKey != null) { prevKey?.let(rs.onSelect) }
        StepButton("\u25C0", "Previous move", rs.cur > 0 || v != null) { if (v != null) onVariationStep(-1) else rs.onSelect(rs.cur - 1) }
        StepButton("\u25B6", "Next move", if (v != null) v.idx < v.ucis.lastIndex else rs.cur < n) { if (v != null) onVariationStep(1) else stepTo(rs.cur + 1) }
        StepButton("\u25B6\u2605", "Next key moment", nextKey != null) { nextKey?.let(stepTo) }
        StepButton("\u23ED", "Last move", rs.cur < n) { rs.onSelect(n) }
    }
    if (rs.rows.isNotEmpty()) Row(Modifier.fillMaxWidth(), Arrangement.Center) { FilterChip(guessOn, { onGuess(!guessOn) }, { Text("Guess first") }) }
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


