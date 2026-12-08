package com.abhinavxt.chessview.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.abhinavxt.chessview.data.insights.Outcome
import com.abhinavxt.chessview.data.insights.Wdl
import com.abhinavxt.chessview.ui.theme.fg
import com.abhinavxt.chessview.ui.theme.results
import kotlin.math.roundToInt

@Composable
fun WdlBar(wdl: Wdl, modifier: Modifier = Modifier, showLabels: Boolean = true) {
    val colors = MaterialTheme.results
    Column(modifier.semantics { contentDescription = "${wdl.wins} wins, ${wdl.draws} draws, ${wdl.losses} losses" }) {
        Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            listOf(Outcome.Win to wdl.wins, Outcome.Draw to wdl.draws, Outcome.Loss to wdl.losses)
                .filter { it.second > 0 }
                .forEach { (o, n) -> Box(Modifier.weight(n.toFloat()).widthIn(min = 2.dp).height(8.dp).background(colors.fg(o))) }
        }
        if (showLabels) {
            Text(
                "${wdl.wins}W ${wdl.draws}D ${wdl.losses}L · ${(wdl.winRate * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
