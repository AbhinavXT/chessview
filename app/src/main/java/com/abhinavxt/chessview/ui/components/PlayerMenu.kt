package com.abhinavxt.chessview.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.widthIn

/** The active player's name in the top bar; opens the list of tracked players. [players] has the owner first. */
@Composable
fun RowScope.PlayerMenu(
    active: String,
    players: List<String>,
    owner: String,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    onManage: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }, modifier = Modifier.semantics { contentDescription = "Player: $active. Change player" }) {
        Text(active, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 120.dp))
        Text(" ▾")
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        players.forEach { p ->
            DropdownMenuItem(
                text = {
                    Row {
                        Text(if (p == owner) "$p (you)" else p, color = if (p == active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                },
                onClick = { open = false; onSelect(p) },
            )
        }
        HorizontalDivider()
        DropdownMenuItem(text = { Text("Add player…") }, onClick = { open = false; onAdd() })
        DropdownMenuItem(text = { Text("Manage players…") }, onClick = { open = false; onManage() })
    }
}
