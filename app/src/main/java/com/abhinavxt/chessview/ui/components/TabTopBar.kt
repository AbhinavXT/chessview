package com.abhinavxt.chessview.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.abhinavxt.chessview.R
import com.abhinavxt.chessview.ui.viewmodel.ImportUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabTopBar(
    title: String,
    importState: ImportUiState,
    onSync: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    scrollBehavior: TopAppBarScrollBehavior? = null,
) {
    val running = importState as? ImportUiState.Running
    Column {
        TopAppBar(
            title = { Text(title, style = MaterialTheme.typography.titleLarge) },
            actions = {
                actions()
                IconButton(onClick = onSync, enabled = running == null) {
                    if (running != null) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(painterResource(R.drawable.ic_sync), contentDescription = "Sync games")
                    }
                }
            },
            scrollBehavior = scrollBehavior,
        )
        if (running != null) {
            val p = running.progress
            if (p != null && p.monthsTotal > 0) {
                LinearProgressIndicator(progress = { p.monthsDone / p.monthsTotal.toFloat() }, modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackTopBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        navigationIcon = {
            IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), contentDescription = "Back") }
        },
        actions = actions,
    )
}
