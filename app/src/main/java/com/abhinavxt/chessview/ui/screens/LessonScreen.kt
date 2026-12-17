package com.abhinavxt.chessview.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.data.database.LessonResultEntity
import com.abhinavxt.chessview.data.learn.Example
import com.abhinavxt.chessview.data.learn.Practice
import com.abhinavxt.chessview.data.learn.drillById
import com.abhinavxt.chessview.data.learn.decodeEvidence
import com.abhinavxt.chessview.ui.components.BackTopBar
import com.abhinavxt.chessview.ui.components.ChessBoard
import com.abhinavxt.chessview.ui.theme.Numeric
import com.abhinavxt.chessview.ui.theme.Spacing
import com.abhinavxt.chessview.ui.viewmodel.LearnViewModel
import com.abhinavxt.chessview.ui.viewmodel.LessonRow
import com.abhinavxt.chessview.ui.viewmodel.LessonStatus
import com.abhinavxt.chessview.ui.viewmodel.MAX_FOCUS
import kotlinx.coroutines.launch

/** Opens game [gameId] at the first bad move the check found, else at the end. */
@Composable
internal fun rememberOpenResult(vm: LearnViewModel, openGameAt: (String, Int?) -> Unit): (LessonResultEntity) -> Unit {
    val scope = rememberCoroutineScope()
    return { r ->
        scope.launch {
            val ply = decodeEvidence(r.evidence).let { e -> e.firstOrNull { !it.good } ?: e.firstOrNull() }?.ply?.plus(1)
            vm.gameUrl(r.gameId)?.let { openGameAt(it, ply) }
        }
    }
}

/** Right / wrong marks, newest first; the symbol and the description carry the meaning, not colour. */
internal fun resultDescription(r: LessonResultEntity, opponents: Map<Long, String>): String {
    val date = java.time.Instant.ofEpochSecond(r.endTime).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("d MMM"))
    return (if (r.success) "Right" else "Wrong") + (opponents[r.gameId]?.let { ", vs $it" } ?: "") + ", $date."
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ResultDots(results: List<LessonResultEntity>, opponents: Map<Long, String>, onOpen: (LessonResultEntity) -> Unit) {
    FlowRow {
        results.forEach { r ->
            val d = resultDescription(r, opponents) + " Open the game."
            Text(
                if (r.success) "✓" else "✗",
                Modifier.minimumInteractiveComponentSize().width(32.dp).semantics { contentDescription = d }.clickable(role = Role.Button) { onOpen(r) },
                style = MaterialTheme.typography.titleMedium,
                color = if (r.success) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
fun LessonScreen(
    vm: LearnViewModel, id: com.abhinavxt.chessview.data.learn.LessonId,
    openGameAt: (String, Int?) -> Unit, onTheme: (String) -> Unit, onExplorer: () -> Unit, onDrill: (String) -> Unit, onBack: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val open = rememberOpenResult(vm, openGameAt)
    val row = state?.row(id)
    DisposableEffect(Unit) { onDispose { vm.clearMessage() } }
    Scaffold(topBar = { BackTopBar(row?.lesson?.title ?: "Lesson", onBack) }) { padding ->
        if (row == null) return@Scaffold
        val l = row.lesson
        val p = row.progress
        LazyColumn(Modifier.padding(padding), contentPadding = androidx.compose.foundation.layout.PaddingValues(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            item { Box2("The rule") { Text(l.rule, style = MaterialTheme.typography.bodyLarge) } }
            item { Box2("Why it matters") { Text(l.why, style = MaterialTheme.typography.bodyMedium) } }
            item { Box2("How to do it") { l.how.forEachIndexed { i, s -> Text("${i + 1}. $s", style = MaterialTheme.typography.bodyMedium) } } }
            item { Box2("Common mistakes") { l.mistakes.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) } } }
            item { Box2("How we'll check it") { Text(l.checkedHow, style = MaterialTheme.typography.bodyMedium) } }
            item {
                Box2("Your games") {
                    if (p.sinceTotal > 0 || p.beforeTotal > 0) Text(
                        (if (row.focus != null) "Before focus: right in ${p.beforeRight} of ${p.beforeTotal} · Since: ${p.sinceRight} of ${p.sinceTotal}"
                        else "Right in ${row.results.count { it.success }} of ${row.results.size} games"),
                        style = MaterialTheme.typography.bodyMedium.merge(Numeric),
                    )
                    if (row.focus != null && !p.learned) Text("Streak ${p.streak} of ${l.learnAfter} to learned", style = MaterialTheme.typography.bodyMedium.merge(Numeric))
                    if (row.results.isEmpty()) Text("No games checked yet. Results appear after your next analysed game.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else {
                        ResultDots(p.recent, state!!.opponents, open)
                        row.results.take(5).forEach { r ->
                            val verdict = if (r.success) "Right" else "Wrong"
                            Text(
                                "$verdict · ${r.message}",
                                Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "${resultDescription(r, state!!.opponents)} ${r.message} Open the game." }
                                    .clickable(role = Role.Button) { open(r) }.minimumInteractiveComponentSize(),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
            val practice = l.practice
            if (practice.any { it !is Practice.YourExamples }) item {
                Box2("Practice") {
                    practice.forEach { pr ->
                        when (pr) {
                            is Practice.LichessTheme -> OutlinedButton({ onTheme(pr.theme) }) { Text(pr.label) }
                            Practice.RepertoireDrill -> OutlinedButton(onExplorer) { Text("Opening explorer") }
                            is Practice.Drill -> drillById(pr.drillId)?.let { OutlinedButton({ onDrill(it.id) }) { Text("Drill: ${it.title}") } }
                            else -> {}
                        }
                    }
                }
            }
            if (l.examples.isNotEmpty()) item { Box2("Examples") { l.examples.forEach { ExampleView(it) } } }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    when (row.status) {
                        LessonStatus.FOCUS -> OutlinedButton({ vm.setFocus(id, false) }, Modifier.fillMaxWidth()) { Text("Stop focusing") }
                        LessonStatus.LEARNED, LessonStatus.SLIPPING -> Text("You've learned this. We keep checking it in your games.", style = MaterialTheme.typography.bodyMedium)
                        LessonStatus.NONE -> Button({ vm.setFocus(id, true) }, Modifier.fillMaxWidth(), enabled = !state!!.full) { Text("Focus on this") }
                    }
                    if (row.status == LessonStatus.NONE && state!!.full) Text("You have $MAX_FOCUS focus lessons; remove one first.", style = MaterialTheme.typography.bodySmall)
                    message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

@Composable
private fun ExampleView(e: Example) {
    val flipped = e.fen.split(' ').getOrNull(1) == "b"
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        ChessBoard(e.fen, flipped, Modifier.fillMaxWidth().padding(horizontal = 40.dp))
        Text(e.caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun Box2(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.fillMaxWidth().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
