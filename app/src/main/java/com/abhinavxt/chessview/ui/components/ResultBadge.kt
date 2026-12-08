package com.abhinavxt.chessview.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.abhinavxt.chessview.data.insights.Outcome
import com.abhinavxt.chessview.ui.theme.container
import com.abhinavxt.chessview.ui.theme.onContainer
import com.abhinavxt.chessview.ui.theme.results

@Composable
fun ResultBadge(outcome: Outcome, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.results
    val (letter, desc) = when (outcome) {
        Outcome.Win -> "W" to "Win"
        Outcome.Draw -> "D" to "Draw"
        Outcome.Loss -> "L" to "Loss"
    }
    Box(
        modifier.size(36.dp).background(colors.container(outcome), MaterialTheme.shapes.small).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Text(letter, color = colors.onContainer(outcome), style = MaterialTheme.typography.titleMedium)
    }
}
