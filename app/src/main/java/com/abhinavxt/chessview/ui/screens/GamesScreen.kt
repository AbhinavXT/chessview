package com.abhinavxt.chessview.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.ui.viewmodel.GamesViewModel
import com.abhinavxt.chessview.ui.viewmodel.ImportUiState
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GamesScreen(viewModel: GamesViewModel, username: String) {
    val games by viewModel.games.collectAsStateWithLifecycle()
    val state by viewModel.importState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state) {
        val msg = when (val s = state) {
            is ImportUiState.Done -> "${s.newGames} new games"
            is ImportUiState.Failed -> s.message
            else -> return@LaunchedEffect
        }
        snackbar.showSnackbar(msg)
        viewModel.messageShown()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Games") },
                actions = {
                    val running = state as? ImportUiState.Running
                    TextButton(onClick = viewModel::import, enabled = running == null) {
                        Text(
                            running?.progress?.let { "Month ${it.monthsDone}/${it.monthsTotal}" }
                                ?: if (running != null) "Importing..." else "Import",
                        )
                    }
                },
            )
        },
    ) { padding ->
        if (games.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("No games yet. Tap Import.")
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(padding)) {
                items(games, key = { it.id }) { GameRow(it, username); HorizontalDivider() }
            }
        }
    }
}

@Composable
private fun GameRow(g: GameEntity, username: String) {
    val white = g.whiteUsername.equals(username, ignoreCase = true)
    val opponent = if (white) g.blackUsername else g.whiteUsername
    val myResult = if (white) g.whiteResult else g.blackResult
    val outcome = when {
        myResult == "win" -> "Won"
        myResult in DRAWS -> "Draw"
        else -> "Lost"
    }
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Column {
            Text("vs $opponent", style = MaterialTheme.typography.titleMedium)
            Text("${if (white) "White" else "Black"} - $outcome - ${g.timeClass}", style = MaterialTheme.typography.bodyMedium)
        }
        Text(DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(g.endTime * 1000)), style = MaterialTheme.typography.bodyMedium)
    }
}

private val DRAWS = setOf("agreed", "repetition", "stalemate", "insufficient", "50move", "timevsinsufficient")
