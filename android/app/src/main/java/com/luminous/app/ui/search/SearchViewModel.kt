package com.luminous.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luminous.app.data.local.SearchHistoryEntity
import com.luminous.app.data.local.SearchHistoryDao
import com.luminous.app.data.remote.explain
import com.luminous.app.data.repository.MusicRepository
import com.luminous.app.data.settings.SettingsRepository
import com.luminous.app.domain.model.ProviderState
import com.luminous.app.domain.model.Track
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val results: List<Track> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val providerMessages: List<String> = emptyList(),
    val history: List<String> = emptyList(),
    val hasSearched: Boolean = false,
    val tookMs: Long = 0L,
)

class SearchViewModel(
    private val music: MusicRepository,
    private val historyDao: SearchHistoryDao,
    private val settings: SettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            historyDao.recent().collect { entries ->
                _uiState.update { it.copy(history = entries.map { e -> e.query }) }
            }
        }
    }

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query, error = null) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update {
                it.copy(results = emptyList(), loading = false, hasSearched = false, providerMessages = emptyList())
            }
            return
        }
        searchJob = viewModelScope.launch {
            delay(350) // debounce
            runSearch(query.trim())
        }
    }

    fun submit(query: String = _uiState.value.query) {
        if (query.isBlank()) return
        searchJob?.cancel()
        _uiState.update { it.copy(query = query) }
        searchJob = viewModelScope.launch { runSearch(query.trim()) }
    }

    fun retry() = submit()

    fun clearQuery() {
        searchJob?.cancel()
        _uiState.update {
            it.copy(query = "", results = emptyList(), error = null, hasSearched = false, loading = false)
        }
    }

    fun clearHistory() = viewModelScope.launch { historyDao.clear() }

    fun removeHistory(query: String) = viewModelScope.launch { historyDao.delete(query) }

    private suspend fun runSearch(query: String) {
        _uiState.update { it.copy(loading = true, error = null) }
        try {
            val result = music.search(query, 20)
            val messages = buildList {
                result.warnings.forEach { add(it) }
                result.providers.filter { it.state != ProviderState.OK }.forEach { p ->
                    val text = p.message.ifBlank { p.state.name.replace('_', ' ').lowercase() }
                    add("${p.provider}: $text")
                }
            }.distinct()
            _uiState.update {
                it.copy(
                    results = result.tracks,
                    loading = false,
                    hasSearched = true,
                    tookMs = result.tookMs,
                    providerMessages = messages,
                    error = null,
                )
            }
            if (result.tracks.isNotEmpty()) {
                historyDao.add(SearchHistoryEntity(query))
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            _uiState.update {
                it.copy(
                    loading = false,
                    hasSearched = true,
                    results = emptyList(),
                    error = explain(e, settings.currentBackendUrl),
                )
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    class Factory(
        private val music: MusicRepository,
        private val history: SearchHistoryDao,
        private val settings: SettingsRepository,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SearchViewModel(music, history, settings) as T
    }
}
