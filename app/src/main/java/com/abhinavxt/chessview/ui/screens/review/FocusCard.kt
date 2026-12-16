package com.abhinavxt.chessview.ui.screens.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.abhinavxt.chessview.data.database.LessonFocusEntity
import com.abhinavxt.chessview.data.database.LessonResultEntity
import com.abhinavxt.chessview.data.learn.LessonId
import com.abhinavxt.chessview.data.learn.decodeEvidence
import com.abhinavxt.chessview.data.learn.lesson
import com.abhinavxt.chessview.data.learn.progress
import com.abhinavxt.chessview.ui.theme.Spacing

enum class FocusVerdict(val glyph: String, val word: String) { RIGHT("✓", "Right"), WRONG("✗", "Wrong"), NONE("–", "Didn't come up") }

/** [ply] is the move index (0 = White's first move); the review jumps to ply + 1. [retry]: opens the Retry at that move. */
data class FocusChip(val ply: Int, val label: String, val retry: Boolean)

data class FocusRowUi(val title: String, val verdict: FocusVerdict, val message: String, val chips: List<FocusChip>, val progress: String)

data class FocusCardUi(val rows: List<FocusRowUi>, val also: String?, val pending: String?)

private const val MAX_LEARNED_ROWS = 2

/**
 * The card for one game. [mine] are all results of the player's own side (any game), [thisGame] the game's id.
 * Null means no card: nothing to show. [moveLabel] names a move index; [retryable] says whether a move can be retried.
 */
fun focusCardUi(
    gameId: Long, focus: List<LessonFocusEntity>, mine: List<LessonResultEntity>, analysed: Boolean,
    moveLabel: (Int) -> String, retryable: (Int) -> Boolean,
): FocusCardUi? {
    val here = mine.filter { it.gameId == gameId }.associateBy { it.lessonId }
    fun title(id: String) = LessonId.entries.firstOrNull { it.name == id }?.let { lesson(it).title } ?: id
    fun row(f: LessonFocusEntity): FocusRowUi {
        val r = here[f.lessonId]?.takeIf { it.applicable }
        val verdict = when { r == null -> FocusVerdict.NONE; r.success -> FocusVerdict.RIGHT; else -> FocusVerdict.WRONG }
        val chips = r?.let { decodeEvidence(it.evidence).map { e -> FocusChip(e.ply, moveLabel(e.ply), !e.good && retryable(e.ply)) } }.orEmpty()
        val id = LessonId.entries.firstOrNull { it.name == f.lessonId }
        val line = if (id == null) "" else {
            val p = progress(mine.filter { it.lessonId == f.lessonId }, f, lesson(id).learnAfter)
            if (f.learnedAt != null) "Learned" else "Streak ${p.streak} of ${lesson(id).learnAfter}"
        }
        return FocusRowUi(title(f.lessonId), verdict, r?.message?.removePrefix("✓ ")?.removePrefix("✗ ") ?: "", chips, line)
    }
    val active = focus.filter { it.active && it.learnedAt == null }.map(::row)
    val learned = focus.filter { it.learnedAt != null && here[it.lessonId]?.applicable == true }.take(MAX_LEARNED_ROWS).map(::row)
    val tracked = focus.filter { it.active || it.learnedAt != null }.map { it.lessonId }.toSet()
    val also = here.values.filter { it.applicable && !it.success && it.lessonId !in tracked }.minByOrNull { it.lessonId }?.let { "Also: ${it.message.removePrefix("✗ ")}" }
    // No rows yet: not analysed, or analysed and the evaluator has not run. Never claim "didn't come up" for that.
    val pending = if (active.isNotEmpty() && here.isEmpty()) (if (analysed) "Checking this game…" else "Your focus will be checked when the analysis finishes.") else null
    if (pending != null) return FocusCardUi(emptyList(), null, pending)
    if (active.isEmpty() && learned.isEmpty() && also == null) return null
    return FocusCardUi(active + learned, also, pending)
}

@Composable
internal fun FocusCard(ui: FocusCardUi, onJump: (Int) -> Unit, onRetry: (Int) -> Unit) {
    ReviewCard {
        Text("Your focus", style = MaterialTheme.typography.titleMedium)
        ui.pending?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        ui.rows.forEach { r ->
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text("${r.verdict.glyph} ${r.verdict.word} · ${r.title}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (r.message.isNotEmpty()) Text(r.message, style = MaterialTheme.typography.bodyMedium)
                if (r.chips.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    r.chips.forEach { c ->
                        AssistChip(onClick = { onJump(c.ply + 1) }, label = { Text(c.label) }, modifier = Modifier.semantics { contentDescription = "Go to move ${c.label}" })
                        if (c.retry) AssistChip(onClick = { onRetry(c.ply) }, label = { Text("Retry") }, modifier = Modifier.semantics { contentDescription = "Retry move ${c.label}" })
                    }
                }
                if (r.progress.isNotEmpty()) Text(r.progress, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        ui.also?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
