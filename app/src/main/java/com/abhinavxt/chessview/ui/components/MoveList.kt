package com.abhinavxt.chessview.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import com.abhinavxt.chessview.data.analysis.Classification
import com.abhinavxt.chessview.ui.theme.Numeric
import com.abhinavxt.chessview.ui.theme.Spacing

/**
 * Non-lazy on purpose: one game is at most ~150 rows and it sits inside a LazyColumn item.
 * [selected] is the index of the highlighted move (-1 for none); [labels] is parallel to [moves] once analysed.
 */
@Composable
fun MoveList(
    moves: List<String>,
    modifier: Modifier = Modifier,
    selected: Int = -1,
    labels: List<Classification?> = emptyList(),
    onSelect: ((Int) -> Unit)? = null,
) {
    if (moves.isEmpty()) {
        Text("No moves recorded", modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val style = MaterialTheme.typography.bodyMedium.merge(Numeric)
    val tint = MaterialTheme.colorScheme.surfaceContainer
    Column(modifier) {
        for (i in moves.indices step 2) {
            val n = i / 2 + 1
            Row(
                Modifier.fillMaxWidth()
                    .background(if (n % 2 == 0) tint else Color.Transparent)
                    .padding(horizontal = Spacing.s),
            ) {
                Text("$n.", Modifier.weight(0.2f).padding(vertical = Spacing.xs).clearAndSetSemantics {}, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Cell(i, moves, selected, labels, onSelect, style)
                if (i + 1 < moves.size) Cell(i + 1, moves, selected, labels, onSelect, style) else Text("", Modifier.weight(0.4f))
            }
        }
    }
}

@Composable
private fun RowScope.Cell(i: Int, moves: List<String>, selected: Int, labels: List<Classification?>, onSelect: ((Int) -> Unit)?, style: TextStyle) {
    val label = labels.getOrNull(i)
    val isSel = i == selected
    val glyph = labelGlyph(label)
    val colour = when (label) {
        Classification.BLUNDER -> MaterialTheme.colorScheme.error
        Classification.MISTAKE, Classification.INACCURACY -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    Row(
        Modifier.weight(0.4f)
            .background(if (isSel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .then(if (onSelect != null) Modifier.clickable { onSelect(i) } else Modifier)
            .padding(horizontal = Spacing.xs, vertical = Spacing.xs)
            .semantics(mergeDescendants = true) {
                this.selected = isSel
                contentDescription = "Move ${i / 2 + 1}, ${if (i % 2 == 0) "White" else "Black"} ${moves[i]}" + (label?.let { ", ${labelName(it)}" } ?: "")
            },
    ) {
        Text(moves[i], style = style)
        if (glyph != null) Text(" $glyph", style = style, color = colour)
    }
}
