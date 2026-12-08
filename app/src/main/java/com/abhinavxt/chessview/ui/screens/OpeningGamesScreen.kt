package com.abhinavxt.chessview.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.data.insights.Side
import com.abhinavxt.chessview.data.insights.Wdl
import com.abhinavxt.chessview.ui.components.BackTopBar
import com.abhinavxt.chessview.ui.components.EmptyState
import com.abhinavxt.chessview.ui.components.GameCard
import com.abhinavxt.chessview.ui.components.WdlBar
import com.abhinavxt.chessview.ui.components.label
import com.abhinavxt.chessview.ui.theme.Spacing
import com.abhinavxt.chessview.ui.viewmodel.GamesViewModel

@Composable
fun OpeningGamesScreen(vm: GamesViewModel, family: String, side: Side, onOpenGame: (String) -> Unit, onBack: () -> Unit) {
    val insights by vm.insights.collectAsStateWithLifecycle()
    val games = remember(insights, family, side) {
        insights?.games?.filter { it.openingFamily == family && it.side == side }
    }
    Scaffold(topBar = { BackTopBar(family, onBack) }) { p ->
        when {
            games == null -> Box(Modifier.fillMaxSize().padding(p), Alignment.Center) { CircularProgressIndicator() }
            games.isEmpty() -> EmptyState("No games", "No games found for this opening.", Modifier.padding(p))
            else -> {
                val wdl = remember(games) { games.fold(Wdl()) { w, g -> w + g.outcome } }
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Spacing.l, end = Spacing.l,
                        top = p.calculateTopPadding() + Spacing.s, bottom = p.calculateBottomPadding() + Spacing.l,
                    ),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    item(key = "summary", contentType = "summary") {
                        Column(Modifier.padding(bottom = Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                            Text("as ${side.label()} · ${games.size} games", style = MaterialTheme.typography.titleSmall)
                            WdlBar(wdl)
                        }
                    }
                    items(games, key = { it.url }, contentType = { "game" }) { g -> GameCard(g, onClick = { onOpenGame(g.url) }) }
                }
            }
        }
    }
}
