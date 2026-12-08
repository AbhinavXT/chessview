package com.abhinavxt.chessview.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abhinavxt.chessview.data.insights.MyGame
import com.abhinavxt.chessview.ui.theme.Numeric
import com.abhinavxt.chessview.ui.theme.Spacing
import com.abhinavxt.chessview.ui.theme.results
import kotlin.math.abs
import kotlin.math.roundToInt

/** One spoken sentence per card, e.g. "Win as White against alkha099, rated 100. Rapid 10+0, resignation. ..." */
internal fun gameDescription(g: MyGame): String = buildString {
    append("${g.outcome.label()} as ${g.side.label()} against ${g.opponent}, rated ${g.opponentRating}. ")
    append("${g.timeClass.replaceFirstChar { it.uppercase() }} ${g.timeControlLabel}, ${g.endReason.label().lowercase()}. ")
    append("Your rating ${g.myRating}")
    g.ratingChange?.let { append(if (it > 0) ", plus $it" else if (it < 0) ", minus ${abs(it)}" else ", unchanged") }
    append(". ")
    g.myAccuracy?.let { append("Accuracy ${it.roundToInt()} percent. ") }
    append(formatDate(g.endTime))
}

@Composable
fun GameCard(g: MyGame, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val results = MaterialTheme.results
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val desc = remember(g) { gameDescription(g) }
    Card(
        colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = desc },
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(onClick = onClick).padding(horizontal = Spacing.m, vertical = Spacing.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            ResultBadge(g.outcome)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(g.opponent, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Text("(${g.opponentRating})", style = MaterialTheme.typography.bodyMedium.merge(Numeric), color = muted, maxLines = 1)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    SideDot(g.side)
                    Text(
                        "${g.side.label()} · ${g.timeControlLabel} · ${g.endReason.label()}",
                        style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(g.myRating.toString(), style = MaterialTheme.typography.titleMedium.merge(Numeric))
                    val d = g.ratingChange
                    if (d != null) {
                        val c = when { d > 0 -> results.win; d < 0 -> results.loss; else -> muted }
                        Text(formatDelta(d), style = MaterialTheme.typography.labelMedium.merge(Numeric), color = c)
                    }
                }
                if (g.myAccuracy != null) {
                    Text(formatAccuracy(g.myAccuracy), style = MaterialTheme.typography.labelSmall.merge(Numeric), color = MaterialTheme.colorScheme.tertiary)
                }
                Text(formatDate(g.endTime), style = MaterialTheme.typography.labelSmall, color = muted, maxLines = 1)
            }
        }
    }
}
