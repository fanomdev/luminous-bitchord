package com.luminous.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luminous.app.data.local.RecentDao
import com.luminous.app.data.local.RecentTrackEntity
import com.luminous.app.data.remote.explain
import com.luminous.app.data.repository.LibraryRepository
import com.luminous.app.data.repository.MusicRepository
import com.luminous.app.data.settings.SettingsRepository
import com.luminous.app.domain.model.ExploreItem
import com.luminous.app.domain.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val charts: List<ExploreItem> = emptyList(),
    val recent: List<Track> = emptyList(),
    val cloudRecent: List<Track> = emptyList(),
    val favorites: List<Track> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val note: String? = null,
)

class HomeViewModel(
    private val music: MusicRepository,
    private val library: LibraryRepository,
    private val settings: SettingsRepository,
    private val recentDao: RecentDao,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch { library.recent.collect { _uiState.update { s -> s.copy(recent = it) } } }
        viewModelScope.launch { library.favorites.collect { _uiState.update { s -> s.copy(favorites = it) } } }
        viewModelScope.launch {
            recentDao.recent().collect { list ->
                _uiState.update { s -> s.copy(cloudRecent = list.map { it.toTrack() }) }
            }
        }
        refresh()
    }

    private fun RecentTrackEntity.toTrack(): Track {
        val provider = when {
            sourceUrl.contains("youtube") -> "youtube_music"
            sourceUrl.contains("apple") -> "apple_music"
            else -> "unknown"
        }
        return Track(
            id = id,
            title = title,
            artist = artist,
            artworkUrl = artworkUrl,
            providers = listOf(provider),
            sourceUrls = if (sourceUrl.isNotBlank()) mapOf(provider to sourceUrl) else emptyMap(),
        )
    }

    fun refresh() = viewModelScope.launch {
        _uiState.update { it.copy(loading = true, error = null) }
        try {
            val (charts, providerError) = music.explore()
            _uiState.update {
                it.copy(
                    charts = charts,
                    loading = false,
                    note = providerError,
                    error = null,
                )
            }
        } catch (e: Throwable) {
            _uiState.update {
                it.copy(loading = false, error = explain(e, settings.currentBackendUrl))
            }
        }
    }
}
