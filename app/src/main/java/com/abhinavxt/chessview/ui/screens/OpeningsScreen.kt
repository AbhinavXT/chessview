package com.abhinavxt.chessview.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.data.insights.Side
import com.abhinavxt.chessview.ui.components.EmptyState
import com.abhinavxt.chessview.ui.components.OpeningRow
import com.abhinavxt.chessview.ui.components.TabTopBar
import com.abhinavxt.chessview.ui.theme.Spacing
import com.abhinavxt.chessview.ui.viewmodel.GamesViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpeningsScreen(vm: GamesViewModel, playerMenu: @Composable RowScope.() -> Unit, onExplore: () -> Unit, onOpenOpening: (family: String, side: Side) -> Unit, openingDue: Int = 0, onReview: () -> Unit = {}) {
    val state by vm.importState.collectAsStateWithLifecycle()
    val player by vm.activePlayer.collectAsStateWithLifecycle()
    val insights by vm.insights.collectAsStateWithLifecycle()
    var sideName by rememberSaveable { mutableStateOf("") } // "" = All
    val side = Side.entries.firstOrNull { it.name == sideName }
    Scaffold(topBar = { TabTopBar("Openings", state, onSync = { vm.import() }, actions = playerMenu) }) { p ->
        val all = insights?.openings
        Column(Modifier.fillMaxSize().padding(top = p.calculateTopPadding())) {
            OutlinedButton(onClick = onExplore, Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.s)) { Text("Explore your moves") }
            if (openingDue > 0) Button(onReview, Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.s)) { Text("Opening review ($openingDue due)") }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.s)) {
                val opts = listOf<Pair<String, Side?>>("All" to null, "As White" to Side.White, "As Black" to Side.Black)
                opts.forEachIndexed { i, (label, s) ->
                    SegmentedButton(
                        selected = side == s,
                        onClick = { sideName = s?.name ?: "" },
                        shape = SegmentedButtonDefaults.itemShape(i, opts.size),
                    ) { Text(label) }
                }
            }
            if (all == null) {
                Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            } else {
                val rows = if (side == null) all else all.filter { it.side == side }
                if (rows.isEmpty()) {
                    EmptyState(
                        "No openings yet",
                        if (all.isEmpty()) "Import $player\u2019s games to see how they do in each opening."
                        else "$player has no games as ${side?.name} yet.",
                    )
                } else {
                    LazyColumn(contentPadding = PaddingValues(bottom = p.calculateBottomPadding())) {
                        items(rows, key = { "${it.side}|${it.family}" }) { s ->
                            OpeningRow(s, onClick = { onOpenOpening(s.family, s.side) })
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}
