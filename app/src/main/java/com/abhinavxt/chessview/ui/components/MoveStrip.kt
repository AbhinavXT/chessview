package com.abhinavxt.chessview.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.abhinavxt.chessview.data.analysis.Classification
import com.abhinavxt.chessview.ui.theme.ChessviewTheme
import com.abhinavxt.chessview.ui.theme.Numeric
import com.abhinavxt.chessview.ui.theme.Spacing

/**
 * Lazy-row item index of the move at 0-based [index]. Each full move is three items: the number chip, White's move,
 * Black's move; so White's move n sits at 3(n-1)+1 and Black's at 3(n-1)+2.
 */
internal fun stripIndex(index: Int) = index / 2 * 3 + 1 + index % 2

/** Scroll offset that centres an item of [item] px in a viewport of [viewport] px (negative = leave room before it). */
internal fun centringOffset(viewport: Int, item: Int) = -(viewport - item) / 2

/** Pixels to scroll so an item at [offset] of [size] px ends up centred between the viewport edges. */
internal fun centringDelta(offset: Int, size: Int, viewStart: Int, viewEnd: Int): Float = (offset + size / 2f) - (viewStart + viewEnd) / 2f

/** Horizontal move list for portrait: the selected move ([selected], -1 for none) is kept centred. */
@Composable
fun MoveStrip(
    moves: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    labels: List<Classification?> = emptyList(),
    onSelect: ((Int) -> Unit)? = null,
) {
    val state = rememberLazyListState()
    val style = MaterialTheme.typography.bodyMedium.merge(Numeric)
    LaunchedEffect(selected, labels) { // labels widen the chips, so re-centre when they arrive
        if (selected !in moves.indices) return@LaunchedEffect
        val target = stripIndex(selected)
        snapshotFlow { state.layoutInfo.viewportSize.width }.first { it > 0 } // layout is empty on first composition
        // Slide from where the strip is; only a far jump (target off screen) snaps first, so a step never snaps then animates.
        var item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
        if (item == null) {
            state.scrollToItem(target)
            item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target } ?: return@LaunchedEffect
        }
        val info = state.layoutInfo
        state.animateScrollBy(centringDelta(item.offset, item.size, info.viewportStartOffset, info.viewportEndOffset), tween(180, easing = FastOutSlowInEasing))
    }
    LazyRow(modifier.fillMaxWidth(), state, horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Spacing.s)) {
        items(moves.size / 2 * 3 + moves.size % 2 * 2) { item ->
            val number = item % 3 == 0
            val i = item / 3 * 2 + item % 3 - 1
            if (number) {
                Text("${item / 3 + 1}.", Modifier.clearAndSetSemantics {}, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val label = labels.getOrNull(i)
                val isSel = i == selected
                Row(
                    Modifier.clip(MaterialTheme.shapes.small)
                        .background(if (isSel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .then(if (onSelect != null) Modifier.clickable { onSelect(i) } else Modifier)
                        .padding(horizontal = Spacing.s, vertical = Spacing.xs)
                        .semantics(mergeDescendants = true) {
                            this.selected = isSel
                            if (onSelect != null) role = Role.Button
                            contentDescription = "Move ${i / 2 + 1}, ${if (i % 2 == 0) "White" else "Black"} ${moves[i]}" + (label?.let { ", ${labelName(it)}" } ?: "")
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    Text(moves[i], style = style)
                    if (labelGlyph(label) != null) ClassificationBadge(label!!, size = 16.dp)
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun MoveStripPreview() = ChessviewTheme {
    MoveStrip(
        listOf("e4", "e5", "Nf3", "Nc6", "Bc4", "Nf6", "Ng5"), selected = 5, onSelect = {},
        labels = listOf(Classification.BEST, Classification.GOOD, Classification.BEST, Classification.INACCURACY, Classification.GOOD, Classification.MISTAKE, Classification.BLUNDER),
    )
}
