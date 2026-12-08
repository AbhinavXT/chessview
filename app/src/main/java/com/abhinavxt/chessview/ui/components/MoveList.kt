package com.abhinavxt.chessview.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.abhinavxt.chessview.ui.theme.Numeric
import com.abhinavxt.chessview.ui.theme.Spacing

/** Non-lazy on purpose: one game is at most ~150 rows and it sits inside a LazyColumn item. */
@Composable
fun MoveList(moves: List<String>, modifier: Modifier = Modifier) {
    if (moves.isEmpty()) {
        Text("No moves recorded", modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val style = MaterialTheme.typography.bodyMedium.merge(Numeric)
    val tint = MaterialTheme.colorScheme.surfaceContainer
    Column(modifier) {
        for (i in moves.indices step 2) {
            val n = i / 2 + 1
            val white = moves[i]
            val black = moves.getOrNull(i + 1)
            Row(
                Modifier.fillMaxWidth()
                    .background(if (n % 2 == 0) tint else Color.Transparent)
                    .padding(horizontal = Spacing.s, vertical = Spacing.xs)
                    .semantics(mergeDescendants = true) { contentDescription = "Move $n, $white" + (black?.let { ", $it" } ?: "") },
            ) {
                Text("$n.", Modifier.weight(0.25f).clearAndSetSemantics {}, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(white, Modifier.weight(0.375f).clearAndSetSemantics {}, style = style)
                Text(black.orEmpty(), Modifier.weight(0.375f).clearAndSetSemantics {}, style = style)
            }
        }
    }
}
