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
import com.abhinavxt.chessview.data.insights.Side
import com.abhinavxt.chessview.ui.components.TabTopBar
import com.abhinavxt.chessview.ui.viewmodel.GamesViewModel

// Placeholder, replaced by the Openings task.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpeningsScreen(vm: GamesViewModel, onOpenOpening: (family: String, side: Side) -> Unit) {
    val state by vm.importState.collectAsStateWithLifecycle()
    Scaffold(topBar = { TabTopBar("Openings", state, onSync = { vm.import() }) }) { p ->
        Box(Modifier.fillMaxSize().padding(p), Alignment.Center) { Text("Openings: coming soon") }
    }
}
