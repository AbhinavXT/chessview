package com.abhinavxt.chessview.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.data.learn.Area
import com.abhinavxt.chessview.data.learn.LessonId
import com.abhinavxt.chessview.ui.theme.Numeric
import com.abhinavxt.chessview.ui.theme.Spacing
import com.abhinavxt.chessview.ui.viewmodel.LearnViewModel
import com.abhinavxt.chessview.ui.viewmodel.LessonRow
import com.abhinavxt.chessview.ui.viewmodel.LessonStatus
import com.abhinavxt.chessview.ui.viewmodel.MAX_FOCUS

private fun Area.title() = when (this) {
    Area.OPENING -> "Openings"; Area.MIDDLEGAME -> "Middlegame"; Area.ENDGAME -> "Endgames"; Area.TACTICS -> "Tactics & habits"
}

private fun LessonRow.summary() =
    if (results.isEmpty()) "No games checked yet" else "Right in ${results.count { it.success }} of ${results.size} games"

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun LearnScreen(
    vm: LearnViewModel, playerMenu: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
    openGameAt: (String, Int?) -> Unit, onLesson: (LessonId) -> Unit, onExplorer: () -> Unit, onTactics: () -> Unit, onThemes: () -> Unit, onDrills: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val open = rememberOpenResult(vm, openGameAt)
    DisposableEffect(Unit) { onDispose { vm.clearMessage() } }
    Scaffold(topBar = { TopAppBar(title = { Text("Learn", style = MaterialTheme.typography.titleLarge) }, actions = playerMenu) }) { padding ->
        val s = state
        if (s == null) { Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }; return@Scaffold }
        LazyColumn(Modifier.padding(padding), contentPadding = PaddingValues(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            item {
                Box2("Your focus") {
                    if (s.focus.isEmpty()) Text("Pick up to $MAX_FOCUS lessons to work on. After each game you play, we check whether you used them.", style = MaterialTheme.typography.bodyMedium)
                    s.focus.forEach { r ->
                        Column(Modifier.fillMaxWidth()) {
                            Text(r.lesson.title, Modifier.clickable(role = Role.Button) { onLesson(r.lesson.id) }.padding(vertical = Spacing.xs), style = MaterialTheme.typography.titleSmall)
                            ResultDots(r.progress.recent, s.opponents, open)
                            Text("Streak ${r.progress.streak} of ${r.lesson.learnAfter} to learned", style = MaterialTheme.typography.bodySmall.merge(Numeric))
                            r.results.firstOrNull()?.let { Text(it.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                    message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                }
            }
            if (s.suggestions.isNotEmpty()) item {
                Box2("Suggested for you") {
                    s.suggestions.forEach { (r, sg) ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).clickable(role = Role.Button) { onLesson(r.lesson.id) }) {
                                Text(r.lesson.title, style = MaterialTheme.typography.titleSmall)
                                Text(sg.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Button({ vm.setFocus(r.lesson.id, true) }, enabled = !s.full) { Text("Focus on this") }
                                if (s.full) Text("You have $MAX_FOCUS focus lessons; remove one first.", Modifier.widthIn(max = 160.dp), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
            Area.entries.forEach { area ->
                item(key = area.name) {
                    Box2(area.title()) {
                        when (area) {
                            Area.OPENING -> TextButton(onExplorer) { Text("Opening explorer") }
                            Area.ENDGAME -> Row { TextButton(onThemes) { Text("Train endgame themes") }; TextButton(onDrills) { Text("Endgame drills") } }
                            Area.TACTICS -> TextButton(onTactics) { Text("Tactics trainer") }
                            Area.MIDDLEGAME -> {}
                        }
                        s.rows.filter { it.lesson.area == area }.forEach { r ->
                            val desc = "${r.lesson.title}. ${r.status.label}. ${r.summary()}"
                            Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = desc }.clickable(role = Role.Button) { onLesson(r.lesson.id) }.padding(vertical = Spacing.xs)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(r.lesson.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                    if (r.status != LessonStatus.NONE) Text(r.status.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                }
                                Text(r.summary(), style = MaterialTheme.typography.bodySmall.merge(Numeric), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
