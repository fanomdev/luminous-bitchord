package com.luminous.app.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.luminous.app.domain.model.Track
import com.luminous.app.ui.components.EmptyState
import com.luminous.app.ui.components.ErrorState
import com.luminous.app.ui.components.LoadingRow
import com.luminous.app.ui.components.SectionHeader
import com.luminous.app.ui.components.TrackRow
import com.luminous.app.ui.components.glass

private val SUGGESTIONS = listOf(
    "Blinding Lights", "Birds of a Feather", "Cruel Summer",
    "Glimpse of Us", "HUMBLE.", "Doja Cat",
)

@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onTrackClick: (Track, List<Track>) -> Unit,
    onDownload: (Track) -> Unit,
) {
    val state by viewModel.uiState.collectAsState()

    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(8.dp))
        Text(
            "Search",
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        )

        OutlinedTextField(
            value = state.query,
            onValueChange = viewModel::onQueryChange,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            placeholder = { Text("Songs, artists, albums…", color = MaterialTheme.colorScheme.onSurfaceVariant) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = viewModel::clearQuery) {
                        Icon(Icons.Rounded.Close, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { viewModel.submit() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = Color.White.copy(alpha = 0.08f),
                cursorColor = MaterialTheme.colorScheme.primary,
            ),
        )

        Spacer(Modifier.height(16.dp))

        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (state.query.isBlank()) {
                item {
                    SectionHeader("Trending searches")
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SUGGESTIONS.forEach { suggestion ->
                            Box(
                                Modifier.clip(RoundedCornerShape(20.dp)).glass(0.07f)
                                    .clickable { viewModel.submit(suggestion) }
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                            ) {
                                Text(suggestion, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
                            }
                        }
                    }
                    Spacer(Modifier.height(28.dp))
                }
                if (state.history.isNotEmpty()) {
                    item {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                            SectionHeader("Recent searches", "Clear") { viewModel.clearHistory() }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    items(state.history) { query ->
                        Row(
                            Modifier.fillMaxWidth().clickable { viewModel.submit(query) }.padding(horizontal = 22.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(14.dp))
                            Text(query, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
                            IconButton(onClick = { viewModel.removeHistory(query) }) {
                                Icon(Icons.Rounded.Close, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                item {
                    Spacer(Modifier.height(32.dp))
                    EmptyState(
                        "Discover music",
                        "Search a song or artist to see real results from the configured providers.",
                    )
                }
            } else {
                if (state.loading) {
                    item { LoadingRow() }
                }
                if (state.error != null) {
                    item { ErrorState(state.error!!) { viewModel.retry() } }
                } else if (state.hasSearched && state.results.isEmpty() && !state.loading) {
                    item {
                        EmptyState(
                            "No results",
                            "No genuine matches found for “${state.query}”. Try a different spelling or artist.",
                        )
                    }
                }
                if (state.providerMessages.isNotEmpty()) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                            state.providerMessages.forEach { msg ->
                                Text(
                                    msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
                if (state.results.isNotEmpty()) {
                    item {
                        Text(
                            "${state.results.size} result${if (state.results.size == 1) "" else "s"} · ${state.tookMs} ms",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
                        )
                    }
                    items(state.results) { track ->
                        TrackRow(
                            track,
                            onClick = { onTrackClick(track, state.results) },
                            trailing = {
                                if (track.canPlay && !track.isLocal) {
                                    androidx.compose.material3.IconButton(onClick = { onDownload(track) }) {
                                        androidx.compose.material3.Text(
                                            "↓",
                                            style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                                            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            },
                        )
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }
}
