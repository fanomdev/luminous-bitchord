package com.luminous.app.ui.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luminous.app.data.remote.explain
import com.luminous.app.data.repository.MusicRepository
import com.luminous.app.data.settings.SettingsRepository
import com.luminous.app.domain.model.ExploreItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExploreUiState(
    val charts: List<ExploreItem> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val note: String? = null,
)

class ExploreViewModel(
    private val music: MusicRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ExploreUiState())
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

    init { refresh() }

    fun refresh() = viewModelScope.launch {
        _uiState.update { it.copy(loading = true, error = null) }
        try {
            val (charts, providerError) = music.explore()
            _uiState.update { it.copy(charts = charts, loading = false, note = providerError) }
        } catch (e: Throwable) {
            _uiState.update { it.copy(loading = false, error = explain(e, settings.currentBackendUrl)) }
        }
    }
}
