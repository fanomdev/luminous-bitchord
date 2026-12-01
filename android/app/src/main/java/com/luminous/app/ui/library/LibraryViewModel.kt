package com.luminous.app.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luminous.app.data.local.PlaylistDao
import com.luminous.app.data.local.PlaylistEntity
import com.luminous.app.data.repository.LibraryRepository
import com.luminous.app.domain.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryUiState(
    val tracks: List<Track> = emptyList(),
    val favorites: List<Track> = emptyList(),
    val favoriteUris: Set<String> = emptySet(),
    val downloads: List<Track> = emptyList(),
    val playlists: List<PlaylistEntity> = emptyList(),
    val query: String = "",
    val message: String? = null,
)

class LibraryViewModel(
    private val library: LibraryRepository,
    private val playlists: PlaylistDao,
) : ViewModel() {
    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch { library.tracks.collect { _uiState.update { s -> s.copy(tracks = it) } } }
        viewModelScope.launch {
            library.favorites.collect { list ->
                _uiState.update { s -> s.copy(favorites = list, favoriteUris = list.map { it.localUri }.toSet()) }
            }
        }
        viewModelScope.launch { playlists.playlists().collect { _uiState.update { s -> s.copy(playlists = it) } } }
        viewModelScope.launch { library.downloaded.collect { _uiState.update { s -> s.copy(downloads = it) } } }
    }

    fun onQueryChange(q: String) = _uiState.update { it.copy(query = q) }

    fun import(uris: List<Uri>) = viewModelScope.launch {
        if (uris.isEmpty()) return@launch
        val count = try {
            library.import(uris)
        } catch (e: Throwable) {
            _uiState.update { it.copy(message = "Import failed: ${e.message ?: "unknown error"}") }
            return@launch
        }
        _uiState.update { it.copy(message = "Imported $count track${if (count == 1) "" else "s"}.") }
    }

    fun toggleFavorite(track: Track) = viewModelScope.launch {
        library.toggleFavorite(track.localUri, track.localUri in _uiState.value.favoriteUris)
    }

    fun remove(track: Track) = viewModelScope.launch { library.remove(track.localUri) }

    fun createPlaylist(name: String) = viewModelScope.launch {
        if (name.isNotBlank()) playlists.insert(PlaylistEntity(name = name.trim()))
    }

    fun deletePlaylist(id: Long) = viewModelScope.launch { playlists.deletePlaylist(id) }

    fun addToPlaylist(id: Long, track: Track) = viewModelScope.launch {
        playlists.addTrack(
            com.luminous.app.data.local.PlaylistTrackEntity(
                playlistId = id,
                trackUri = track.localUri,
                position = System.currentTimeMillis().toInt(),
            )
        )
    }

    fun downloadTrack(track: Track) = viewModelScope.launch {
        _uiState.update { it.copy(message = "Downloading ${track.title}…") }
        val ok = library.downloadRemote(track)
        _uiState.update {
            it.copy(message = if (ok) "Saved ${track.title} to Downloads." else "Could not download ${track.title}. The stream may be unavailable.")
        }
    }

    fun importDownloads(uris: List<Uri>) = viewModelScope.launch {
        if (uris.isEmpty()) return@launch
        val count = library.importDownloads(uris)
        _uiState.update {
            it.copy(message = "Saved $count song${if (count == 1) "" else "s"} to your offline library.")
        }
    }

    fun removeDownload(track: Track) = viewModelScope.launch {
        library.removeDownload(track.localUri.removePrefix("file://"), track.localUri.removePrefix("file://"))
    }

    fun clearAllImported() = viewModelScope.launch {
        library.clearAll()
        _uiState.update { it.copy(message = "All imported track references removed.") }
    }

    fun clearMessage() = _uiState.update { it.copy(message = null) }

    @Suppress("UNCHECKED_CAST")
    class Factory(
        private val library: LibraryRepository,
        private val playlists: PlaylistDao,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T = LibraryViewModel(library, playlists) as T
    }
}
