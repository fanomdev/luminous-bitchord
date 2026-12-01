package com.luminous.app.ui.home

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luminous.app.domain.model.ExploreItem
import com.luminous.app.domain.model.Track
import com.luminous.app.ui.components.ArtworkImage
import com.luminous.app.ui.components.EmptyState
import com.luminous.app.ui.components.ErrorState
import com.luminous.app.ui.components.LoadingRow
import com.luminous.app.ui.components.SectionHeader
import com.luminous.app.ui.components.TrackRow
import com.luminous.app.ui.components.glass

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onSettings: () -> Unit,
    onMood: (String) -> Unit,
    onChartClick: (ExploreItem) -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onImport: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val recentItems = (state.recent + state.cloudRecent).distinctBy { it.id }.take(8)

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).glass(0.08f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("✦", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Luminous", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                    Text("Good to see you", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onSettings) {
                    Icon(Icons.Rounded.Settings, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        item {
            SectionHeader("Find your mood")
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                listOf("Energy", "Chill", "Focus", "Relax", "Discovery", "Late Night").forEach { mood ->
                    Box(
                        Modifier.clip(RoundedCornerShape(18.dp)).glass(0.07f)
                            .clickable { onMood(mood) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text(mood, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }

        item {
            SectionHeader("Top picks for you")
            Spacer(Modifier.height(12.dp))
            if (state.loading) {
                LoadingRow()
            } else if (state.error != null) {
                ErrorState(state.error!!) { viewModel.refresh() }
            } else if (state.charts.isEmpty()) {
                EmptyState(
                    "No chart data",
                    state.note ?: "Live charts are unavailable right now. Search for a song to discover music.",
                )
            } else {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    state.charts.take(10).forEach { item ->
                        ChartCard(item) { onChartClick(item) }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }

        item {
            SectionHeader("Recently played")
            Spacer(Modifier.height(8.dp))
            if (recentItems.isEmpty()) {
                EmptyState(
                    "Nothing played yet",
                    "Search for a song or import your own audio to build a listening history.",
                    "Import music",
                ) { onImport() }
            } else {
                recentItems.forEach { track ->
                    TrackRow(track, onClick = { onTrackClick(track, recentItems) })
                }
            }
            Spacer(Modifier.height(28.dp))
        }

        item {
            SectionHeader("Your favorites")
            Spacer(Modifier.height(8.dp))
            if (state.favorites.isEmpty()) {
                EmptyState("No favorites yet", "Favorite local tracks to see them here.")
            } else {
                state.favorites.take(5).forEach { track ->
                    TrackRow(track, onClick = { onTrackClick(track, state.favorites) })
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun ChartCard(item: ExploreItem, onClick: () -> Unit) {
    Column(
        Modifier.width(148.dp).clickable { onClick() },
    ) {
        Box {
            ArtworkImage(item.artworkUrl, Modifier.fillMaxWidth().height(148.dp), radius = 18.dp)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            item.title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            item.artist,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
