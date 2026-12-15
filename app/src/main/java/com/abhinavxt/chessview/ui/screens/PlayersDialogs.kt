package com.abhinavxt.chessview.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.abhinavxt.chessview.ui.viewmodel.AddState

/** Renders [state] and sends intents; the add itself runs in the ViewModel, so dismissing while busy does not stop it. */
@Composable
fun AddPlayerDialog(state: AddState, onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val busy = state is AddState.Busy
    val error = (state as? AddState.Error)?.message
    LaunchedEffect(state) { if (state is AddState.Done) onDismiss() }
    fun submit() { if (!busy && name.isNotBlank()) onAdd(name.trim().lowercase()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add player") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("chess.com username") },
                singleLine = true,
                enabled = !busy,
                isError = error != null,
                supportingText = { Text(error ?: "Lowercase is fine; case does not matter.") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = ::submit, enabled = !busy && name.isNotBlank(), modifier = Modifier.semantics { contentDescription = "Add player" }) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Add")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (busy) "Close" else "Cancel") } },
    )
}

@Composable
fun ManagePlayersDialog(players: List<String>, owner: String, onRemove: (String) -> Unit, onDismiss: () -> Unit) {
    var confirm by rememberSaveable { mutableStateOf<String?>(null) }
    val target = confirm
    if (target != null) {
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Remove $target?") },
            text = { Text("Their games, analysis and puzzles are deleted from this phone. Games shared with other tracked players are kept.") },
            confirmButton = {
                TextButton(onClick = { onRemove(target); confirm = null }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Players") },
        text = {
            Column {
                players.forEach { p ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (p == owner) "$p (you)" else p, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        if (p != owner) {
                            TextButton(onClick = { confirm = p }, modifier = Modifier.semantics { contentDescription = "Remove $p" }) { Text("Remove") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
