package com.luminous.app.ui.explore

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
import com.luminous.app.ui.components.ArtworkImage
import com.luminous.app.ui.components.EmptyState
import com.luminous.app.ui.components.ErrorState
import com.luminous.app.ui.components.LoadingRow
import com.luminous.app.ui.components.SectionHeader
import com.luminous.app.ui.components.glass

@Composable
fun ExploreScreen(
    viewModel: ExploreViewModel,
    onMood: (String) -> Unit,
    onChartClick: (ExploreItem) -> Unit,
) {
    val state by viewModel.uiState.collectAsState()

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Text(
                "Explore",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            )
        }
        item {
            SectionHeader("Find your sound")
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                listOf("energy", "chill", "focus", "relax", "discovery", "late night").forEach { mood ->
                    Box(
                        Modifier.clip(RoundedCornerShape(20.dp)).glass(0.07f)
                            .clickable { onMood(mood) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(
                            mood.replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
        item { SectionHeader("Trending now", "Refresh") { viewModel.refresh() } }
        item { Spacer(Modifier.height(8.dp)) }

        if (state.loading) {
            item { LoadingRow() }
        }
        if (state.error != null) {
            item { ErrorState(state.error!!) { viewModel.refresh() } }
        } else if (state.charts.isEmpty() && !state.loading) {
            item {
                EmptyState(
                    "Charts unavailable",
                    state.note ?: "No live chart data was returned. Search for a song instead.",
                    "Retry",
                ) { viewModel.refresh() }
            }
        } else {
            items(state.charts) { item ->
                Row(
                    Modifier.fillMaxWidth().clickable { onChartClick(item) }.padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${state.charts.indexOf(item) + 1}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(26.dp),
                    )
                    ArtworkImage(item.artworkUrl, Modifier.size(54.dp), radius = 10.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            item.title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            item.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
