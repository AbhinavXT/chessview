package com.abhinavxt.chessview.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.abhinavxt.chessview.ui.theme.ChessviewTheme
import com.abhinavxt.chessview.ui.theme.Numeric
import com.abhinavxt.chessview.ui.theme.Spacing

/** One engine line: [eval] is display text such as "+1.3" or "−M2"; [san] is the continuation in SAN; [pv] the same in UCI. */
data class EngineLine(val eval: String, val san: String, val pv: List<String> = emptyList())

/**
 * Collapsible panel of the engine's best lines. [loading] shows a progress bar under the header; [message] replaces
 * the rows (e.g. "Lines after analysis finishes"); [depth] is shown in the header when known.
 */
@Composable
fun EngineLines(
    lines: List<EngineLine>,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    depth: Int? = null,
    loading: Boolean = false,
    message: String? = null,
    /** When set, each row is a button that plays that line (index into [lines]). */
    onLineClick: ((Int) -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onToggle)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    stateDescription = if (expanded) "Expanded" else "Collapsed"
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            Text("Engine lines", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            if (depth != null) Text("depth $depth", style = MaterialTheme.typography.labelMedium.merge(Numeric), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (expanded) "Hide" else "Show", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        if (!expanded) return@Column
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "Calculating lines" })
        if (message != null) Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else lines.forEachIndexed { i, l ->
            Row(
                Modifier.fillMaxWidth()
                    .then(if (onLineClick != null) Modifier.heightIn(min = 48.dp).clickable(onClickLabel = "Play this line", role = Role.Button) { onLineClick(i) } else Modifier)
                    .semantics(mergeDescendants = true) { contentDescription = "Line ${i + 1}, evaluation ${l.eval}, ${l.san}" },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Text(
                        l.eval, Modifier.widthIn(min = 48.dp).padding(horizontal = Spacing.s, vertical = Spacing.xs),
                        style = MaterialTheme.typography.labelLarge.merge(Numeric), color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                Text(l.san, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EngineLinesPreview() = ChessviewTheme {
    EngineLines(
        listOf(EngineLine("+1.3", "Bxe5 dxe5 Qd5 Qe2 Nf6 Nc3 Bb4"), EngineLine("+0.9", "Nf3 Nc6 Bb5"), EngineLine("−M2", "Qh5 g6 Qxg6#")),
        expanded = true, onToggle = {}, depth = 18, loading = true,
    )
}
