package com.abhinavxt.chessview.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.ui.components.BackTopBar
import com.abhinavxt.chessview.ui.theme.AppSettings
import com.abhinavxt.chessview.ui.theme.Appearance
import com.abhinavxt.chessview.ui.theme.BoardColors
import com.abhinavxt.chessview.ui.theme.ThemeChoice

@Composable
fun SettingsScreen(settings: AppSettings, onBack: () -> Unit) {
    val theme by settings.theme.collectAsStateWithLifecycle()
    val appearance by settings.appearance.collectAsStateWithLifecycle()
    val deep by settings.deepAnalysis.collectAsStateWithLifecycle()
    val auto by settings.autoAnalyse.collectAsStateWithLifecycle()
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val context = LocalContext.current
    val version = remember(context) { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "" }
    Scaffold(topBar = { BackTopBar("Settings", onBack) }) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Section("Theme")
            // Two swatches per row keeps each one wide enough for its name.
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ThemeChoice.entries.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { t -> Swatch(t, t == theme, appearance, Modifier.weight(1f)) { settings.setTheme(t) } }
                        if (row.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
            Section("Appearance")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.selectableGroup()) {
                Appearance.entries.forEach { a ->
                    FilterChip(selected = a == appearance, onClick = { settings.setAppearance(a) }, label = { Text(a.label) })
                }
            }
            Section("Analysis")
            Text("Batch analysis depth", style = MaterialTheme.typography.titleSmall)
            Column(Modifier.selectableGroup()) {
                DepthRow("Quick", "about 3 minutes per game", !deep) { settings.setDeepAnalysis(false) }
                DepthRow("Deep", "about 10 minutes per game", deep) { settings.setDeepAnalysis(true) }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Analyse new games automatically", style = MaterialTheme.typography.bodyLarge)
                    Text("Only while a focus lesson is active. Uses battery.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(auto, onCheckedChange = {
                    settings.setAutoAnalyse(it)
                    if (it && Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                })
            }
            val guess by settings.guessFirst.collectAsStateWithLifecycle()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Guess before reveal (game review)", style = MaterialTheme.typography.bodyLarge)
                    Text("Stepping through a game stops before your mistakes so you can find a better move first.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(guess, onCheckedChange = settings::setGuessFirst)
            }
            Section("About")
            Text("ChessView ${version}".trim(), style = MaterialTheme.typography.bodyMedium)
            Text("Licensed GPL-3. Analysis by Stockfish (sf_19).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Chess pieces: cburnett set by Colin M.L. Burnett (GPLv2+ / BSD / GFDL).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.size(16.dp))
        }
    }
}

@Composable
private fun Section(title: String) = Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))

@Composable
private fun DepthRow(title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().selectable(selected, onClick = onClick, role = Role.RadioButton).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected, onClick = null)
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A theme's name, its primary colours and a 2x2 mini board, drawn in the theme's own colours for the current mode. */
@Composable
private fun Swatch(t: ThemeChoice, selected: Boolean, appearance: Appearance, modifier: Modifier, onClick: () -> Unit) {
    val dark = when (appearance) { Appearance.System -> androidx.compose.foundation.isSystemInDarkTheme(); Appearance.Light -> false; Appearance.Dark -> true }
    val s = t.scheme(dark)
    Card(
        modifier.selectable(selected, onClick = onClick, role = Role.RadioButton).semantics { stateDescription = if (selected) "Selected" else "Not selected" },
        colors = CardDefaults.cardColors(containerColor = s.surface, contentColor = s.onSurface),
        border = BorderStroke(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MiniBoard(t.board)
            Column(Modifier.weight(1f)) {
                Text(t.label, style = MaterialTheme.typography.titleSmall)
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(s.primary, s.secondary, s.tertiary).forEach { Box(Modifier.size(16.dp).clip(CircleShape).background(it)) }
                }
            }
        }
    }
}

@Composable
private fun MiniBoard(b: BoardColors) {
    Column(Modifier.clip(MaterialTheme.shapes.extraSmall).clearAndSetSemantics { }) { // decorative
        Row { Box(Modifier.size(20.dp).background(b.light)); Box(Modifier.size(20.dp).background(b.dark)) }
        Row { Box(Modifier.size(20.dp).background(b.dark)); Box(Modifier.size(20.dp).background(b.light)) }
    }
}
