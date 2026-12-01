package com.luminous.app.ui.lyrics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luminous.app.data.remote.explain
import com.luminous.app.data.repository.LyricsRepository
import com.luminous.app.data.settings.SettingsRepository
import com.luminous.app.domain.model.LyricsBundle
import com.luminous.app.domain.model.LyricsResult
import com.luminous.app.domain.model.Track
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LyricsUiState(
    val track: Track? = null,
    val bundle: LyricsBundle? = null,
    val selected: Int = 0,
    val loading: Boolean = false,
    val error: String? = null,
)

class LyricsViewModel(
    private val repository: LyricsRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(LyricsUiState())
    val state: StateFlow<LyricsUiState> = _state.asStateFlow()

    private var job: Job? = null
    private var lastKey: String = ""

    fun load(track: Track, force: Boolean = false) {
        val key = "${track.title}|${track.artist}|${track.album}|${track.durationMs}"
        if (!force && key == lastKey && _state.value.bundle != null) return
        lastKey = key
        job?.cancel()
        _state.update { it.copy(track = track, loading = true, error = null, bundle = null, selected = 0) }
        job = viewModelScope.launch {
            try {
                val bundle = repository.load(
                    title = clean(track.title),
                    artist = clean(track.artist),
                    album = clean(track.album),
                    durationMs = track.durationMs,
                    forceRefresh = force,
                )
                val preferred = settings.settings.first().lyricsProvider
                val ordered = reorder(bundle, preferred)
                _state.update {
                    it.copy(bundle = ordered, loading = false, error = null, selected = bestIndex(ordered))
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                _state.update {
                    it.copy(loading = false, error = explain(e, settings.currentBackendUrl))
                }
            }
        }
    }

    fun select(index: Int) = _state.update { it.copy(selected = index) }

    fun currentLineIndex(positionMs: Long, offsetMs: Long = 0L): Int {
        val lines = selectedResult()?.lines.orEmpty()
        if (lines.isEmpty()) return -1
        val target = positionMs - offsetMs
        var index = -1
        for (i in lines.indices) {
            if (lines[i].timeMs <= target) index = i else break
        }
        return index
    }

    fun selectedResult(): LyricsResult? = _state.value.bundle?.results?.getOrNull(_state.value.selected)

    private fun clean(value: String): String =
        value.replace(Regex("\\s*\\((?:official|lyrics?|audio|live|hd|hq)[^)]*\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*\\[[^]]*\\]"), "")
            .trim()

    private fun reorder(bundle: LyricsBundle, preferred: String): LyricsBundle {
        if (preferred == "auto") return bundle
        val sorted = bundle.results.sortedByDescending { it.provider == preferred }
        return bundle.copy(results = sorted)
    }

    private fun bestIndex(bundle: LyricsBundle): Int {
        val results = bundle.results
        val synced = results.indexOfFirst { it.synced && it.lines.isNotEmpty() }
        if (synced >= 0) return synced
        return results.indexOfFirst { it.lyricsContent.isNotBlank() }.takeIf { it >= 0 } ?: 0
    }

    @Suppress("UNCHECKED_CAST")
    class Factory(
        private val repository: LyricsRepository,
        private val settings: SettingsRepository,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T = LyricsViewModel(repository, settings) as T
    }
}
