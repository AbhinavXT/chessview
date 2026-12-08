package com.abhinavxt.chessview.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhinavxt.chessview.ui.components.TabTopBar
import com.abhinavxt.chessview.ui.viewmodel.GamesViewModel

// Placeholder, replaced by the Games list task.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GamesScreen(vm: GamesViewModel, onOpenGame: (url: String) -> Unit) {
    val state by vm.importState.collectAsStateWithLifecycle()
    Scaffold(topBar = { TabTopBar("Games", state, onSync = { vm.import() }) }) { p ->
        Box(Modifier.fillMaxSize().padding(p), Alignment.Center) { Text("Games: coming soon") }
    }
}
