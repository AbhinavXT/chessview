package com.abhinavxt.chessview.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.abhinavxt.chessview.ui.components.BackTopBar
import com.abhinavxt.chessview.ui.viewmodel.GamesViewModel

// Placeholder, replaced by the Game detail task.
@Composable
fun GameDetailScreen(vm: GamesViewModel, url: String, onBack: () -> Unit) {
    Scaffold(topBar = { BackTopBar("Game", onBack) }) { p ->
        Box(Modifier.fillMaxSize().padding(p), Alignment.Center) { Text("Game detail: coming soon") }
    }
}
