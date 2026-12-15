package com.abhinavxt.chessview.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.abhinavxt.chessview.ui.theme.ChessviewTheme
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import com.abhinavxt.chessview.data.analysis.Classification
import com.abhinavxt.chessview.ui.theme.Numeric
import com.abhinavxt.chessview.ui.theme.Spacing

/** Row (pair of moves) holding the move at 0-based [index]. */
internal fun rowOf(index: Int) = index / 2

/**
 * Non-lazy by default: one game is at most ~150 rows and it sits inside a LazyColumn item. Pass a [state] to get a
 * lazy list (needs a bounded height) that scrolls to keep the selected move visible.
 * [selected] is the index of the highlighted move (-1 for none); [labels] is parallel to [moves] once analysed.
 */
@Composable
fun MoveList(
    moves: List<String>,
    modifier: Modifier = Modifier,
    selected: Int = -1,
    labels: List<Classification?> = emptyList(),
    onSelect: ((Int) -> Unit)? = null,
    state: LazyListState? = null,
) {
    if (moves.isEmpty()) {
        Text("No moves recorded", modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val style = MaterialTheme.typography.bodyMedium.merge(Numeric)
    if (state == null) {
        Column(modifier) { for (i in moves.indices step 2) MoveRow(i, moves, selected, labels, onSelect, style) }
        return
    }
    LaunchedEffect(selected) {
        if (selected < 0) return@LaunchedEffect
        val row = rowOf(selected)
        val info = state.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == row }
        val fullyVisible = item != null && item.offset >= info.viewportStartOffset && item.offset + item.size <= info.viewportEndOffset - info.afterContentPadding
        if (!fullyVisible) state.animateScrollToItem((row - 1).coerceAtLeast(0))
    }
    LazyColumn(modifier, state) { items((moves.size + 1) / 2) { MoveRow(it * 2, moves, selected, labels, onSelect, style) } }
}

@Composable
private fun MoveRow(i: Int, moves: List<String>, selected: Int, labels: List<Classification?>, onSelect: ((Int) -> Unit)?, style: TextStyle) {
    val n = i / 2 + 1
    Row(
        Modifier.fillMaxWidth()
            .background(if (n % 2 == 0) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent)
            .padding(horizontal = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$n.", Modifier.weight(0.2f).padding(vertical = Spacing.xs).clearAndSetSemantics {}, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Cell(i, moves, selected, labels, onSelect, style)
        if (i + 1 < moves.size) Cell(i + 1, moves, selected, labels, onSelect, style) else Text("", Modifier.weight(0.4f))
    }
}

@Composable
private fun RowScope.Cell(i: Int, moves: List<String>, selected: Int, labels: List<Classification?>, onSelect: ((Int) -> Unit)?, style: TextStyle) {
    val label = labels.getOrNull(i)
    val isSel = i == selected
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        modifier = Modifier.weight(0.4f)
            .clip(MaterialTheme.shapes.small)
            .background(if (isSel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .then(if (onSelect != null) Modifier.clickable { onSelect(i) } else Modifier)
            .padding(horizontal = Spacing.xs, vertical = Spacing.xs)
            .semantics(mergeDescendants = true) {
                this.selected = isSel
                if (onSelect != null) role = Role.Button
                contentDescription = "Move ${i / 2 + 1}, ${if (i % 2 == 0) "White" else "Black"} ${moves[i]}" + (label?.let { ", ${labelName(it)}" } ?: "")
            },
    ) {
        Text(moves[i], style = style)
        if (labelGlyph(label) != null) ClassificationBadge(label!!, size = 16.dp)
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun MoveListPreview() = ChessviewTheme {
    MoveList(
        listOf("e4", "e5", "Nf3", "Nc6", "Bc4", "Nf6", "Ng5"), selected = 5, state = rememberLazyListState(),
        labels = listOf(Classification.BEST, Classification.GOOD, Classification.BEST, Classification.INACCURACY, Classification.GOOD, Classification.MISTAKE, Classification.BLUNDER),
        onSelect = {}, modifier = androidx.compose.ui.Modifier.height(160.dp),
    )
}
