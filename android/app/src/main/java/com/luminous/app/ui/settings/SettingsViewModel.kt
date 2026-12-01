package com.luminous.app.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luminous.app.R
import com.luminous.app.data.remote.explain
import com.luminous.app.data.repository.MusicRepository
import com.luminous.app.data.settings.AppSettings
import com.luminous.app.data.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val connection: String? = null,
    val checking: Boolean = false,
    val providerStatus: String = "Not checked yet",
    val lastSuccess: String = "—",
    val lastError: String = "—",
    val responseMs: Long = 0L,
    val lastChange: String? = null,
)

class SettingsViewModel(
    private val settings: SettingsRepository,
    private val music: MusicRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settings.settings.collect { _uiState.update { it.copy(settings = it.settings) } }
        }
    }

    fun setBackendUrl(url: String) = viewModelScope.launch {
        settings.setBackendUrl(url)
        _uiState.update { it.copy(connection = "Backend address saved: ${settings.currentBackendUrl}") }
    }

    /** Update UI instantly, then persist — switches must never feel unresponsive. */
    private fun apply(label: String, change: (AppSettings) -> AppSettings, persist: suspend () -> Unit) {
        _uiState.update { it.copy(settings = change(it.settings), lastChange = "$label saved") }
        viewModelScope.launch { persist() }
    }

    fun clearChange() = _uiState.update { it.copy(lastChange = null) }

    fun setTheme(v: String) = apply("Theme", { it.copy(themeMode = v) }, { settings.setTheme(v) })
    fun setAccent(v: String) = apply("Accent", { it.copy(accent = v) }, { settings.setAccent(v) })
    fun setCustomAccent(argb: Int) = apply("Accent", { it.copy(accent = "custom", customAccentArgb = argb) }, { settings.setCustomAccent(argb); settings.setAccent("custom") })
    fun setDynamic(v: Boolean) = apply("Accent colors", { it.copy(dynamicColor = v) }, { settings.setDynamic(v) })
    fun setGlass(v: Float) = apply("Glass", { it.copy(glassIntensity = v) }, { settings.setGlass(v) })
    fun setTransparency(v: Float) = apply("Transparency", { it.copy(transparency = v) }, { settings.setTransparency(v) })
    fun setBlur(v: Float) = apply("Blur", { it.copy(blurIntensity = v) }, { settings.setBlur(v) })
    fun setBorder(v: Float) = apply("Border", { it.copy(borderBrightness = v) }, { settings.setBorder(v) })
    fun setAnimation(v: Float) = apply("Animation", { it.copy(animationIntensity = v) }, { settings.setAnimation(v) })
    fun setReducedMotion(v: Boolean) = apply("Reduced motion", { it.copy(reducedMotion = v) }, { settings.setReducedMotion(v) })
    fun setSmooth(v: Boolean) = apply("Transitions", { it.copy(smoothTransitions = v) }, { settings.setSmoothTransitions(v) })
    fun setArtworkAnimation(v: Boolean) = apply("Artwork animation", { it.copy(artworkAnimation = v) }, { settings.setArtworkAnimation(v) })
    fun setGlassAnimation(v: Boolean) = apply("Glass animation", { it.copy(glassAnimation = v) }, { settings.setGlassAnimation(v) })
    fun setCompact(v: Boolean) = apply("Compact layout", { it.copy(compactLayout = v) }, { settings.setCompact(v) })
    fun setRounded(v: Boolean) = apply("Rounded artwork", { it.copy(roundedArtwork = v) }, { settings.setRoundedArtwork(v) })
    fun setDensity(v: Float) = apply("Density", { it.copy(interfaceDensity = v) }, { settings.setDensity(v) })
    fun setGapless(v: Boolean) = apply("Gapless", { it.copy(gapless = v) }, { settings.setGapless(v) })
    fun setCrossfade(v: Int) = apply("Crossfade", { it.copy(crossfadeMs = v) }, { settings.setCrossfade(v) })
    fun setNormalization(v: Boolean) = apply("Normalization", { it.copy(normalization = v) }, { settings.setNormalization(v) })
    fun setAudioQuality(v: String) = apply("Quality", { it.copy(audioQuality = v) }, { settings.setAudioQuality(v) })
    fun setEqualizer(v: Boolean) = apply("Equalizer", { it.copy(equalizerEnabled = v) }, { settings.setEqualizer(v) })
    fun setEqPreset(v: Int) = apply("EQ preset", { it.copy(equalizerPreset = v) }, { settings.setEqualizerPreset(v) })
    fun setBass(v: Boolean) = apply("Bass boost", { it.copy(bassBoost = v) }, { settings.setBassBoost(v) })
    fun setBassStrength(v: Int) = apply("Bass", { it.copy(bassBoostStrength = v.toShort()) }, { settings.setBassStrength(v) })
    fun setPlaybackBehavior(v: String) = apply("Audio focus", { it.copy(playbackBehavior = v) }, { settings.setPlaybackBehavior(v) })
    fun setDownloadLocation(v: String) = apply("Storage", { it.copy(downloadLocation = v) }, { settings.setDownloadLocation(v) })
    fun setOfflineOnly(v: Boolean) = apply("Offline only", { it.copy(offlineOnly = v) }, { settings.setOfflineOnly(v) })
    fun setDownloadQuality(v: String) = apply("Quality", { it.copy(downloadQuality = v) }, { settings.setDownloadQuality(v) })
    fun setLyricsEnabled(v: Boolean) = apply("Lyrics", { it.copy(lyricsEnabled = v) }, { settings.setLyricsEnabled(v) })
    fun setLyricsProvider(v: String) = apply("Lyrics source", { it.copy(lyricsProvider = v) }, { settings.setLyricsProvider(v) })
    fun setLyricsAutoScroll(v: Boolean) = apply("Auto-scroll", { it.copy(lyricsAutoScroll = v) }, { settings.setLyricsAutoScroll(v) })

    /** Real network request; reports failure honestly with response time. */
    fun testConnection() = viewModelScope.launch {
        _uiState.update { it.copy(checking = true, connection = null) }
        val started = System.currentTimeMillis()
        try {
            val health = music.health()
            val ms = System.currentTimeMillis() - started
            val providers = health.providers.orEmpty().joinToString(", ") { "${it.provider}=${it.state}" }
            _uiState.update {
                it.copy(
                    checking = false,
                    connection = "Connected to ${settings.currentBackendUrl} (v${health.version}) in ${ms} ms",
                    responseMs = ms,
                    lastSuccess = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date()),
                    providerStatus = providers,
                    lastError = "—",
                )
            }
        } catch (e: Throwable) {
            val ms = System.currentTimeMillis() - started
            _uiState.update {
                it.copy(
                    checking = false,
                    connection = explain(e, settings.currentBackendUrl),
                    responseMs = ms,
                    lastError = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date()) +
                        " · ${e.javaClass.simpleName}",
                )
            }
        }
    }

    fun runDiagnostics() = viewModelScope.launch {
        _uiState.update { it.copy(checking = true) }
        val started = System.currentTimeMillis()
        try {
            val status = music.providerStatus(probe = true)
            val ms = System.currentTimeMillis() - started
            val text = buildList {
                add("runtime: ${status.runtime ?: "unknown"}")
                add("youtube: ${if (status.youtubeEnabled == true) "enabled" else "disabled"}")
                add("apple token: ${if (status.appleConfigured == true) "configured" else "missing"}")
                add("musixmatch: ${if (status.musixmatchConfigured == true) "configured" else "missing"}")
                add("genius: ${if (status.geniusConfigured == true) "configured" else "missing"}")
            }.joinToString(" · ")
            _uiState.update {
                it.copy(
                    checking = false,
                    providerStatus = text,
                    responseMs = ms,
                    lastSuccess = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date()),
                )
            }
        } catch (e: Throwable) {
            _uiState.update {
                it.copy(
                    checking = false,
                    providerStatus = "Diagnostics failed: ${e.javaClass.simpleName}",
                    lastError = "Diagnostics: ${e.javaClass.simpleName}",
                )
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    class Factory(
        private val settings: SettingsRepository,
        private val music: MusicRepository,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T = SettingsViewModel(settings, music) as T
    }
}
