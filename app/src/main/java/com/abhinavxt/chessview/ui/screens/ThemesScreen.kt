package com.abhinavxt.chessview.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.data.puzzles.ThemeLine
import com.abhinavxt.chessview.ui.components.BackTopBar
import com.abhinavxt.chessview.ui.theme.Spacing
import com.abhinavxt.chessview.ui.viewmodel.TacticsViewModel

@Composable
fun ThemesScreen(vm: TacticsViewModel, onPick: (String) -> Unit, onBack: () -> Unit) {
    val stats by vm.stats.collectAsStateWithLifecycle(null)
    Scaffold(topBar = { BackTopBar("Train by theme", onBack) }) { padding ->
        if (stats == null) LinearProgressIndicator(Modifier.padding(padding).fillMaxWidth())
        else LazyColumn(Modifier.padding(padding), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            items(stats!!.themes, key = { it.tag }) { ThemeRow(it) { onPick(it.tag) } }
        }
    }
}

@Composable
private fun ThemeRow(t: ThemeLine, onClick: () -> Unit) {
    val pct = t.successPct
    val summary = if (pct == null) "New" else "${t.attempts} tried · $pct%"
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "${t.name}, $summary" }.clickable(role = Role.Button, onClick = onClick).padding(horizontal = Spacing.l, vertical = Spacing.s)) {
        Text(t.name, style = MaterialTheme.typography.bodyLarge)
        Text(
            summary,
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (pct != null) LinearProgressIndicator(progress = { pct / 100f }, Modifier.fillMaxWidth(), drawStopIndicator = {}) // no end dot: it read as an unexplained marker
    }
}
