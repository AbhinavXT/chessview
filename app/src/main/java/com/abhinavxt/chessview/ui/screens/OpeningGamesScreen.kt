package com.abhinavxt.chessview.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.abhinavxt.chessview.data.insights.Side
import com.abhinavxt.chessview.ui.components.BackTopBar
import com.abhinavxt.chessview.ui.viewmodel.GamesViewModel

// Placeholder, replaced by the Openings task.
@Composable
fun OpeningGamesScreen(vm: GamesViewModel, family: String, side: Side, onOpenGame: (String) -> Unit, onBack: () -> Unit) {
    Scaffold(topBar = { BackTopBar(family, onBack) }) { p ->
        Box(Modifier.fillMaxSize().padding(p), Alignment.Center) { Text("Opening games: coming soon") }
    }
}
