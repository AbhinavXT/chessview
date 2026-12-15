package com.abhinavxt.chessview.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.abhinavxt.chessview.chess.sqName

private val CHOICES = listOf('q' to "♛", 'r' to "♜", 'b' to "♝", 'n' to "♞")

/** Asks for the promotion piece; [onPick] gets the full UCI (from + to + piece). */
@Composable
fun PromotionPicker(from: Int, to: Int, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Promote to") },
        text = {
            Row {
                for ((p, g) in CHOICES) TextButton(onClick = { onPick(sqName(from) + sqName(to) + p) }) { Text(g) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
