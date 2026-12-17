package com.abhinavxt.chessview.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.data.insights.EndReason
import com.abhinavxt.chessview.data.insights.MyGame
import com.abhinavxt.chessview.data.insights.Outcome
import com.abhinavxt.chessview.data.insights.Side
import com.abhinavxt.chessview.data.insights.Stats
import com.abhinavxt.chessview.data.insights.latestRatingClass
import com.abhinavxt.chessview.data.insights.Wdl
import com.abhinavxt.chessview.data.insights.slowerHint
import com.abhinavxt.chessview.ui.components.EmptyState
import com.abhinavxt.chessview.ui.components.RatingChart
import com.abhinavxt.chessview.ui.components.ResultBadge
import com.abhinavxt.chessview.ui.components.SideDot
import com.abhinavxt.chessview.ui.components.TabTopBar
import com.abhinavxt.chessview.ui.components.WdlBar
import com.abhinavxt.chessview.ui.components.formatAccuracy
import com.abhinavxt.chessview.ui.components.formatDate
import com.abhinavxt.chessview.ui.components.games
import com.abhinavxt.chessview.ui.components.wins
import com.abhinavxt.chessview.ui.components.draws
import com.abhinavxt.chessview.ui.components.losses
import com.abhinavxt.chessview.ui.components.wdlSpoken
import com.abhinavxt.chessview.ui.components.label
import com.abhinavxt.chessview.ui.theme.Numeric
import com.abhinavxt.chessview.ui.theme.Spacing
import com.abhinavxt.chessview.ui.theme.fg
import com.abhinavxt.chessview.ui.theme.results
import com.abhinavxt.chessview.ui.viewmodel.GamesViewModel
import com.abhinavxt.chessview.ui.viewmodel.ImportUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(vm: GamesViewModel, playerMenu: @Composable RowScope.() -> Unit, onOpenGame: (String) -> Unit) {
    val player by vm.activePlayer.collectAsStateWithLifecycle()
    val importState by vm.importState.collectAsStateWithLifecycle()
    val insights by vm.insights.collectAsStateWithLifecycle()
    Scaffold(topBar = { TabTopBar("Stats", importState, onSync = { vm.import() }, actions = playerMenu) }) { padding ->
        val ins = insights
        when {
            ins == null -> Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
            ins.games.isEmpty() -> EmptyState(
                if ((importState as? ImportUiState.Running)?.username == player) "Importing $player\u2019s games\u2026" else "No stats for $player yet",
                "Import their chess.com games to see the numbers.",
                Modifier.padding(padding), "Import" to { vm.import() },
            )
            else -> {
                val s = ins.stats
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = Spacing.l, end = Spacing.l,
                        top = padding.calculateTopPadding() + Spacing.s, bottom = padding.calculateBottomPadding() + Spacing.l,
                    ),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    item("overview") { OverviewCard(s) }
                    item("rating") { RatingCard(s) }
                    item("split") { SplitCard(s) }
                    item("streaks") { StreaksCard(s) }
                    item("accuracy") { AccuracyCard(s) }
                    item("endings") { EndingsCard(s) }
                    s.bestWin?.let { g -> item("best") { BestWinCard(g, onOpenGame) } }
                    if (s.topOpponents.isNotEmpty()) item("opponents") { OpponentsCard(s) }
                }
            }
        }
    }
}

@Composable
private fun StatCard(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

@Composable
private fun Muted(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

private fun pct(w: Wdl) = "${(w.winRate * 100).roundToInt()}%"
private fun cap(s: String) = s.replaceFirstChar { it.uppercase() }

@Composable
private fun OverviewCard(s: Stats) = StatCard("Overview") {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
        Text(pct(s.overall), style = MaterialTheme.typography.displaySmall.merge(Numeric))
        Muted("win rate over ${games(s.overall.total)}", Modifier.padding(bottom = Spacing.s))
    }
    WdlBar(s.overall)
}

@Composable
private fun RatingCard(s: Stats) = StatCard("Rating") {
    val classes = s.byTimeClass.map { it.first }.filter { (s.ratingSeries[it]?.size ?: 0) >= 2 }
    if (classes.isEmpty()) {
        Muted("Play at least two rated games in a time control to see its rating chart.")
        return@StatCard
    }
    var selected by rememberSaveable { mutableStateOf(latestRatingClass(s.ratingSeries, classes)) }
    val tc = if (selected in classes) selected else classes.first()
    if (classes.size > 1) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            classes.forEachIndexed { i, c ->
                SegmentedButton(
                    selected = c == tc, onClick = { selected = c },
                    shape = SegmentedButtonDefaults.itemShape(i, classes.size),
                ) { Text(cap(c), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
    val points = s.ratingSeries.getValue(tc)
    val peak = s.peakRating[tc]
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
        Text((s.currentRating[tc] ?: points.last().rating).toString(), style = MaterialTheme.typography.headlineMedium.merge(Numeric))
        if (peak != null) Muted("Peak ${peak.rating} · ${formatDate(peak.endTime)}", Modifier.padding(bottom = Spacing.xs))
    }
    RatingChart(points, label = cap(tc))
}

@Composable
private fun SplitRow(label: String, wdl: Wdl, leading: (@Composable () -> Unit)? = null) {
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            leading?.invoke()
            Text(label, style = MaterialTheme.typography.titleSmall)
        }
        WdlBar(wdl)
    }
}

@Composable
private fun SplitCard(s: Stats) = StatCard("By colour and time control") {
    Side.entries.forEach { side ->
        SplitRow(side.label(), s.bySide[side] ?: Wdl()) { SideDot(side) }
    }
    if (s.byTimeClass.isNotEmpty()) {
        Muted("By time control")
        s.byTimeClass.forEach { (tc, w) -> SplitRow("${cap(tc)} · score ${(w.score * 100).roundToInt()}%", w) }
        slowerHint(s.byTimeClass)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun StreaksCard(s: Stats) = StatCard("Streaks") {
    val st = s.streaks
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.xl)) {
        Column {
            Text(st.longestWin.toString(), style = MaterialTheme.typography.headlineMedium.merge(Numeric))
            Muted("longest win streak")
        }
        Column {
            val o = st.currentOutcome
            Text(
                when (o) {
                    null -> "–"
                    Outcome.Win -> wins(st.current)
                    Outcome.Draw -> draws(st.current)
                    Outcome.Loss -> losses(st.current)
                },
                style = MaterialTheme.typography.headlineMedium.merge(Numeric),
                color = if (o == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.results.fg(o),
            )
            Muted("current streak")
        }
    }
}

@Composable
private fun AccuracyCard(s: Stats) = StatCard("Accuracy") {
    if (s.averageAccuracy == null) {
        Muted("No games with accuracy yet.")
    } else {
        Text(formatAccuracy(s.averageAccuracy), style = MaterialTheme.typography.headlineMedium.merge(Numeric))
        Muted("average, from ${games(s.accuracyGames)} with accuracy")
    }
}

@Composable
private fun EndingsColumn(title: String, rows: List<Pair<EndReason, Int>>, color: Color, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        if (rows.isEmpty()) Muted("None yet")
        val top = rows.maxOfOrNull { it.second } ?: 1
        rows.take(5).forEach { (reason, n) ->
            Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "${reason.label()}, $n" }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(reason.label(), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(n.toString(), style = MaterialTheme.typography.bodySmall.merge(Numeric))
                }
                Box(Modifier.padding(top = 2.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    Box(Modifier.fillMaxWidth(n.toFloat() / top).height(4.dp).clip(RoundedCornerShape(2.dp)).background(color))
                }
            }
        }
    }
}

@Composable
private fun EndingsCard(s: Stats) = StatCard("How games end") {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.l)) {
        EndingsColumn("Wins", s.winEndings, MaterialTheme.results.win, Modifier.weight(1f))
        EndingsColumn("Losses", s.lossEndings, MaterialTheme.results.loss, Modifier.weight(1f))
    }
}

@Composable
private fun BestWinCard(g: MyGame, onOpen: (String) -> Unit) {
    val desc = "Best win, against ${g.opponent}, rated ${g.opponentRating}, ${formatDate(g.endTime)}"
    Card(
        Modifier.fillMaxWidth().clickable { onOpen(g.url) }.semantics(mergeDescendants = true) { contentDescription = desc },
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(Modifier.padding(Spacing.l), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            ResultBadge(Outcome.Win)
            Column(Modifier.weight(1f)) {
                Text("Best win", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(g.opponent, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Muted("${g.timeClass.let(::cap)} · ${formatDate(g.endTime)}")
            }
            Text(g.opponentRating.toString(), style = MaterialTheme.typography.headlineSmall.merge(Numeric))
        }
    }
}

@Composable
private fun OpponentsCard(s: Stats) = StatCard("Frequent opponents") {
    s.topOpponents.forEach { o ->
        Column(
            Modifier.semantics(mergeDescendants = true) {
                contentDescription = "${o.name}, ${games(o.wdl.total)}, ${wdlSpoken(o.wdl)}"
            },
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(o.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Muted(games(o.wdl.total))
            }
            WdlBar(o.wdl, showLabels = false)
        }
    }
}
