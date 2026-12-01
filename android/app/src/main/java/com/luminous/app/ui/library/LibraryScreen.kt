package com.luminous.app.ui.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.luminous.app.domain.model.Track
import com.luminous.app.ui.components.EmptyState
import com.luminous.app.ui.components.SectionHeader
import com.luminous.app.ui.components.TrackRow
import com.luminous.app.ui.components.glass

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onTrackClick: (Track, List<Track>) -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    var tab by remember { mutableStateOf(0) }
    var showPlaylistDialog by remember { mutableStateOf(false) }
    var playlistName by remember { mutableStateOf("") }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris -> viewModel.import(uris) }

    val downloadLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris -> viewModel.importDownloads(uris) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Text(
                    "Library",
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                )
            }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    listOf("Songs", "Favorites", "Downloads", "Playlists").forEachIndexed { index, label ->
                        Box(
                            Modifier.clip(RoundedCornerShape(20.dp))
                                .glass(if (tab == index) 0.13f else 0.04f)
                                .clickable { tab = index }
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (tab == index) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }

            item { state.message?.let {
                SectionHeader(it, "Dismiss") { viewModel.clearMessage() }
                Spacer(Modifier.height(8.dp))
            } }

            when (tab) {
                0 -> {
                    if (state.tracks.isEmpty()) {
                        item {
                            EmptyState(
                                "Your library is empty",
                                "Import audio files you own to play them offline. Provider metadata is not local audio.",
                                "Import music",
                            ) { importLauncher.launch("audio/*") }
                        }
                    } else {
                        item { SectionHeader("${state.tracks.size} imported") }
                        items(state.tracks) { track ->
                            TrackRow(
                                track,
                                onClick = { onTrackClick(track, state.tracks) },
                                favorite = state.favoriteUris.contains(track.localUri),
                                onFavorite = { viewModel.toggleFavorite(track) },
                                trailing = {
                                    TextButton(onClick = { viewModel.remove(track) }) {
                                        Text("Remove", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                },
                            )
                        }
                    }
                }
                1 -> {
                    if (state.favorites.isEmpty()) {
                        item { EmptyState("No favorites", "Tap the heart on an imported track to favorite it.") }
                    } else {
                        items(state.favorites) { track ->
                            TrackRow(
                                track,
                                onClick = { onTrackClick(track, state.favorites) },
                                favorite = true,
                                onFavorite = { viewModel.toggleFavorite(track) },
                            )
                        }
                    }
                }
                2 -> {
                    item {
                        SectionHeader("Offline library", "Add music") { downloadLauncher.launch("audio/*") }
                        Spacer(Modifier.height(8.dp))
                    }
                    if (state.downloads.isEmpty()) {
                        item {
                            EmptyState(
                                "No downloads yet",
                                "Copy audio files you own into Luminous to play them offline. No provider audio is downloaded.",
                                "Add music",
                            ) { downloadLauncher.launch("audio/*") }
                        }
                    } else {
                        item {
                            Text(
                                "${state.downloads.size} songs saved offline · plays without internet",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp),
                            )
                        }
                        items(state.downloads) { track ->
                            TrackRow(
                                track,
                                onClick = { onTrackClick(track, state.downloads) },
                                trailing = {
                                    TextButton(onClick = { viewModel.removeDownload(track) }) {
                                        Text("Remove", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                },
                            )
                        }
                    }
                }
                else -> {
                    item {
                        SectionHeader("Your playlists")
                        Spacer(Modifier.height(8.dp))
                    }
                    if (state.playlists.isEmpty()) {
                        item { EmptyState("No playlists", "Create a playlist from your imported music.") }
                    } else {
                        items(state.playlists) { playlist ->
                            Row(
                                Modifier.fillMaxWidth().clickable { showPlaylistDialog = true }
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(playlist.name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
                                TextButton(onClick = { viewModel.deletePlaylist(playlist.id) }) {
                                    Text("Delete", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(90.dp)) }
        }

        ExtendedFloatingActionButton(
            onClick = { importLauncher.launch("audio/*") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            icon = { Icon(Icons.Rounded.Add, null) },
            text = { Text("Import") },
        )
    }

    if (showPlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showPlaylistDialog = false },
            title = { Text("New playlist") },
            text = {
                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.createPlaylist(playlistName)
                    playlistName = ""
                    showPlaylistDialog = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showPlaylistDialog = false }) { Text("Cancel") } },
        )
    }
}
