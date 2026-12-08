package com.abhinavxt.chessview.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import com.abhinavxt.chessview.R
import com.abhinavxt.chessview.data.insights.GameFilter
import com.abhinavxt.chessview.data.insights.Outcome
import com.abhinavxt.chessview.data.insights.Side
import com.abhinavxt.chessview.ui.theme.Spacing

@Composable
fun GameFilterBar(
    filter: GameFilter,
    timeClasses: List<String>,
    count: Int,
    onFilter: (GameFilter) -> Unit,
    modifier: Modifier = Modifier,
    resetKey: Int = 0,
) {
    // The local text is the only owner of what is shown; it is cleared from outside only by bumping [resetKey].
    var text by rememberSaveable { mutableStateOf(filter.query) }
    var seenReset by rememberSaveable { mutableIntStateOf(resetKey) }
    if (seenReset != resetKey) { seenReset = resetKey; text = "" }
    val keyboard = LocalSoftwareKeyboardController.current
    Column(modifier.padding(horizontal = Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it; onFilter(filter.copy(query = it)) },
            label = { Text("Search opponent") },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
            trailingIcon = if (text.isNotEmpty()) {
                { IconButton(onClick = { text = ""; onFilter(filter.copy(query = "")) }) { Icon(painterResource(R.drawable.ic_close), "Clear search") } }
            } else null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            timeClasses.forEach { tc ->
                Chip(tc.replaceFirstChar { it.uppercase() }, filter.timeClass == tc) {
                    onFilter(filter.copy(timeClass = if (filter.timeClass == tc) null else tc))
                }
            }
            Outcome.entries.forEach { o ->
                Chip(o.label(), filter.outcome == o) { onFilter(filter.copy(outcome = if (filter.outcome == o) null else o)) }
            }
            Side.entries.forEach { s ->
                Chip(s.label(), filter.side == s) { onFilter(filter.copy(side = if (filter.side == s) null else s)) }
            }
            if (filter.isActive) AssistChip(onClick = { text = ""; onFilter(GameFilter()) }, label = { Text("Clear") })
        }
        Text(
            games(count),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = Spacing.xs),
        )
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) =
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
