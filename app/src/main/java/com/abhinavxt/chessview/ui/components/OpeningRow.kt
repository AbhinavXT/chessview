package com.abhinavxt.chessview.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abhinavxt.chessview.data.insights.OpeningStat
import com.abhinavxt.chessview.ui.theme.Spacing
import kotlin.math.roundToInt

@Composable
fun OpeningRow(stat: OpeningStat, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val w = stat.wdl
    val side = stat.side.label()
    val desc = "${stat.family} as $side, ${w.total} games, ${w.wins} wins, ${w.draws} draws, ${w.losses} losses"
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.l, vertical = Spacing.m)
            .clearAndSetSemantics { contentDescription = desc; role = Role.Button },
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(stat.family, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            SideDot(stat.side)
            Text(
                "As $side · ${w.total} games · ${(w.winRate * 100).roundToInt()}% wins",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        WdlBar(w, showLabels = false, modifier = Modifier.padding(top = Spacing.xs))
    }
}
