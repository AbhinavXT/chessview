package com.abhinavxt.chessview.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.data.insights.GameFilter
import com.abhinavxt.chessview.data.insights.MyGame
import com.abhinavxt.chessview.data.insights.Wdl
import com.abhinavxt.chessview.ui.components.EmptyState
import com.abhinavxt.chessview.ui.components.GameCard
import com.abhinavxt.chessview.ui.components.GameFilterBar
import com.abhinavxt.chessview.ui.components.TabTopBar
import com.abhinavxt.chessview.ui.components.formatMonth
import com.abhinavxt.chessview.ui.theme.Spacing
import com.abhinavxt.chessview.ui.viewmodel.GamesViewModel
import com.abhinavxt.chessview.ui.viewmodel.ImportUiState
import java.time.Instant
import java.time.ZoneId

internal data class MonthGroup(val key: String, val title: String, val wdl: Wdl, val games: List<MyGame>)

/** Groups consecutive games (input is newest first) by local calendar month. */
internal fun groupByMonth(games: List<MyGame>, zone: ZoneId = ZoneId.systemDefault()): List<MonthGroup> {
    val out = ArrayList<MonthGroup>()
    var cur = ArrayList<MyGame>()
    var curKey = ""
    fun flush() {
        if (cur.isNotEmpty()) out += MonthGroup(curKey, formatMonth(cur[0].endTime), cur.fold(Wdl()) { w, g -> w + g.outcome }, cur)
    }
    for (g in games) {
        val d = Instant.ofEpochSecond(g.endTime).atZone(zone)
        val k = "m-%04d%02d".format(d.year, d.monthValue)
        if (k != curKey) { flush(); cur = ArrayList(); curKey = k }
        cur += g
    }
    flush()
    return out
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GamesScreen(vm: GamesViewModel, playerMenu: @Composable RowScope.() -> Unit, onOpenGame: (url: String) -> Unit) {
    val player by vm.activePlayer.collectAsStateWithLifecycle()
    val importState by vm.importState.collectAsStateWithLifecycle()
    val insights by vm.insights.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val filtered by vm.filteredGames.collectAsStateWithLifecycle()
    val scroll = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val listState = rememberLazyListState()
    var resetKey by rememberSaveable { mutableIntStateOf(0) }
    val groups = remember(filtered) { filtered?.let { groupByMonth(it) } }

    // Jump to top only when a new newest game arrives, not on re-entry from detail.
    var lastNewest by rememberSaveable { mutableStateOf<String?>(null) }
    val newest = insights?.games?.firstOrNull()?.url
    LaunchedEffect(newest) {
        if (newest != null && lastNewest != null && lastNewest != newest) listState.scrollToItem(0)
        if (newest != null) lastNewest = newest
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = { TabTopBar("Games", importState, onSync = { vm.import() }, actions = playerMenu, scrollBehavior = scroll) },
    ) { p ->
        val ins = insights
        when {
            ins == null || groups == null -> Box(Modifier.fillMaxSize().padding(p), Alignment.Center) { CircularProgressIndicator() }
            ins.games.isEmpty() -> if ((importState as? ImportUiState.Running)?.username == player) EmptyState("Importing $player\u2019s games\u2026", "This can take a while for a long history. Games appear as each month arrives.", Modifier.padding(p))
            else EmptyState("No games for $player yet", "Pull down or tap sync to import their chess.com games.", Modifier.padding(p), "Import" to { vm.import() })
            else -> PullToRefreshBox(
                isRefreshing = importState is ImportUiState.Running,
                onRefresh = { vm.import() },
                modifier = Modifier.padding(top = p.calculateTopPadding()),
            ) {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(bottom = p.calculateBottomPadding() + Spacing.l),
                ) {
                    item(key = "filters", contentType = "filters") {
                        GameFilterBar(filter, ins.timeClasses, filtered?.size ?: 0, vm::setFilter, resetKey = resetKey)
                    }
                    if (groups.isEmpty()) {
                        item(key = "none", contentType = "none") {
                            val q = filter.query.trim()
                            val others = filter.copy(query = "").isActive
                            val body = when {
                                q.isEmpty() -> "Try fewer filters."
                                others -> "No games match “$q” and your filters."
                                else -> "No games against “$q”."
                            }
                            EmptyState("No games match", body, Modifier.padding(vertical = Spacing.xl), "Clear filters" to { vm.setFilter(GameFilter()); resetKey++ })
                        }
                    }
                    groups.forEach { m ->
                        stickyHeader(key = m.key, contentType = "month") { MonthHeader(m) }
                        items(m.games, key = { it.url }, contentType = { "game" }) { g ->
                            GameCard(g, onClick = { onOpenGame(g.url) }, modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.xs))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthHeader(m: MonthGroup) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = Spacing.l, vertical = Spacing.s),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(m.title, style = MaterialTheme.typography.titleSmall)
        Text(
            "${m.wdl.wins}W ${m.wdl.draws}D ${m.wdl.losses}L",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
