package com.luminous.app.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore("luminous_settings")

const val DEFAULT_BACKEND = "https://luminous-gateway.ayanbasit269.workers.dev"

data class AppSettings(
    val backendUrl: String = DEFAULT_BACKEND,
    // Appearance
    val themeMode: String = "system", // system | dark | light | amoled
    val accent: String = "violet",     // purple|violet|blue|cyan|green|pink|red|custom
    val customAccentArgb: Int = 0xFFB388FF.toInt(),
    val dynamicColor: Boolean = true,
    val glassIntensity: Float = 0.65f,
    val transparency: Float = 0.55f,
    val blurIntensity: Float = 0.7f,
    val borderBrightness: Float = 0.5f,
    val animationIntensity: Float = 0.7f,
    val reducedMotion: Boolean = false,
    val smoothTransitions: Boolean = true,
    val artworkAnimation: Boolean = true,
    val glassAnimation: Boolean = true,
    val compactLayout: Boolean = false,
    val roundedArtwork: Boolean = true,
    val interfaceDensity: Float = 1.0f,
    // Sound
    val gapless: Boolean = true,
    val crossfadeMs: Int = 0,
    val normalization: Boolean = false,
    val audioQuality: String = "auto",
    val equalizerEnabled: Boolean = false,
    val equalizerPreset: Int = 0,
    val bassBoost: Boolean = false,
    val bassBoostStrength: Short = 0,
    val playbackBehavior: String = "continue", // continue | pause | stop
    // Downloads / library
    val downloadLocation: String = "internal", // internal | external
    val offlineOnly: Boolean = false,
    val downloadQuality: String = "standard",
    // Lyrics
    val lyricsEnabled: Boolean = true,
    val lyricsProvider: String = "auto",
    val lyricsAutoScroll: Boolean = true,
)

/** Synchronous mirror for components that cannot collect a Flow (Media3 service). */
object PlaybackPrefs {
    @Volatile var gapless: Boolean = true
    @Volatile var crossfadeMs: Int = 0
    @Volatile var normalization: Boolean = false
    @Volatile var equalizerEnabled: Boolean = false
    @Volatile var equalizerPreset: Int = 0
    @Volatile var bassBoost: Boolean = false
    @Volatile var bassBoostStrength: Short = 0
    @Volatile var playbackBehavior: String = "continue"
    @Volatile var revision: Int = 0
}

class SettingsRepository(private val context: Context) {
    private object K {
        val BACKEND = stringPreferencesKey("backend_url")
        val THEME = stringPreferencesKey("theme_mode")
        val ACCENT = stringPreferencesKey("accent")
        val CUSTOM_ACCENT = intPreferencesKey("custom_accent_argb")
        val DYNAMIC = booleanPreferencesKey("dynamic_color")
        val GLASS = floatPreferencesKey("glass_intensity")
        val TRANSPARENCY = floatPreferencesKey("transparency")
        val BLUR = floatPreferencesKey("blur_intensity")
        val BORDER = floatPreferencesKey("border_brightness")
        val ANIM = floatPreferencesKey("animation_intensity")
        val REDUCED = booleanPreferencesKey("reduced_motion")
        val SMOOTH = booleanPreferencesKey("smooth_transitions")
        val ART_ANIM = booleanPreferencesKey("artwork_animation")
        val GLASS_ANIM = booleanPreferencesKey("glass_animation")
        val COMPACT = booleanPreferencesKey("compact_layout")
        val ROUNDED = booleanPreferencesKey("rounded_artwork")
        val DENSITY = floatPreferencesKey("interface_density")
        val GAPLESS = booleanPreferencesKey("gapless")
        val CROSSFADE = intPreferencesKey("crossfade_ms")
        val NORMALIZATION = booleanPreferencesKey("normalization")
        val QUALITY = stringPreferencesKey("audio_quality")
        val EQ = booleanPreferencesKey("equalizer_enabled")
        val EQ_PRESET = intPreferencesKey("equalizer_preset")
        val BASS = booleanPreferencesKey("bass_boost")
        val BASS_STRENGTH = intPreferencesKey("bass_strength")
        val PLAYBACK = stringPreferencesKey("playback_behavior")
        val DOWNLOAD_LOC = stringPreferencesKey("download_location")
        val OFFLINE = booleanPreferencesKey("offline_only")
        val DOWNLOAD_QUALITY = stringPreferencesKey("download_quality")
        val LYRICS = booleanPreferencesKey("lyrics_enabled")
        val LYRICS_PROVIDER = stringPreferencesKey("lyrics_provider")
        val LYRICS_AUTOSCROLL = booleanPreferencesKey("lyrics_autoscroll")
    }

    @Volatile
    var currentBackendUrl: String = DEFAULT_BACKEND
        private set

    val settings: Flow<AppSettings> = context.settingsStore.data.map { p ->
        AppSettings(
            backendUrl = p[K.BACKEND] ?: DEFAULT_BACKEND,
            themeMode = p[K.THEME] ?: "system",
            accent = p[K.ACCENT] ?: "violet",
            customAccentArgb = p[K.CUSTOM_ACCENT] ?: 0xFFB388FF.toInt(),
            dynamicColor = p[K.DYNAMIC] ?: true,
            glassIntensity = p[K.GLASS] ?: 0.65f,
            transparency = p[K.TRANSPARENCY] ?: 0.55f,
            blurIntensity = p[K.BLUR] ?: 0.7f,
            borderBrightness = p[K.BORDER] ?: 0.5f,
            animationIntensity = p[K.ANIM] ?: 0.7f,
            reducedMotion = p[K.REDUCED] ?: false,
            smoothTransitions = p[K.SMOOTH] ?: true,
            artworkAnimation = p[K.ART_ANIM] ?: true,
            glassAnimation = p[K.GLASS_ANIM] ?: true,
            compactLayout = p[K.COMPACT] ?: false,
            roundedArtwork = p[K.ROUNDED] ?: true,
            interfaceDensity = p[K.DENSITY] ?: 1.0f,
            gapless = p[K.GAPLESS] ?: true,
            crossfadeMs = p[K.CROSSFADE] ?: 0,
            normalization = p[K.NORMALIZATION] ?: false,
            audioQuality = p[K.QUALITY] ?: "auto",
            equalizerEnabled = p[K.EQ] ?: false,
            equalizerPreset = p[K.EQ_PRESET] ?: 0,
            bassBoost = p[K.BASS] ?: false,
            bassBoostStrength = (p[K.BASS_STRENGTH] ?: 0).toShort(),
            playbackBehavior = p[K.PLAYBACK] ?: "continue",
            downloadLocation = p[K.DOWNLOAD_LOC] ?: "internal",
            offlineOnly = p[K.OFFLINE] ?: false,
            downloadQuality = p[K.DOWNLOAD_QUALITY] ?: "standard",
            lyricsEnabled = p[K.LYRICS] ?: true,
            lyricsProvider = p[K.LYRICS_PROVIDER] ?: "auto",
            lyricsAutoScroll = p[K.LYRICS_AUTOSCROLL] ?: true,
        )
    }

    suspend fun seed() {
        val s = settings.first()
        currentBackendUrl = s.backendUrl
        syncPlaybackPrefs(s)
    }

    private fun syncPlaybackPrefs(s: AppSettings) {
        PlaybackPrefs.gapless = s.gapless
        PlaybackPrefs.crossfadeMs = s.crossfadeMs
        PlaybackPrefs.normalization = s.normalization
        PlaybackPrefs.equalizerEnabled = s.equalizerEnabled
        PlaybackPrefs.equalizerPreset = s.equalizerPreset
        PlaybackPrefs.bassBoost = s.bassBoost
        PlaybackPrefs.bassBoostStrength = s.bassBoostStrength
        PlaybackPrefs.playbackBehavior = s.playbackBehavior
        PlaybackPrefs.revision++
    }

    // Typed writes avoid the unchecked cast that made some preferences fail to persist.
    private suspend fun save(key: Preferences.Key<String>, value: String) {
        context.settingsStore.edit { it[key] = value }
        syncPlaybackPrefs(settings.first())
    }
    private suspend fun save(key: Preferences.Key<Boolean>, value: Boolean) {
        context.settingsStore.edit { it[key] = value }
        syncPlaybackPrefs(settings.first())
    }
    private suspend fun save(key: Preferences.Key<Float>, value: Float) {
        context.settingsStore.edit { it[key] = value }
        syncPlaybackPrefs(settings.first())
    }
    private suspend fun save(key: Preferences.Key<Int>, value: Int) {
        context.settingsStore.edit { it[key] = value }
        syncPlaybackPrefs(settings.first())
    }

    suspend fun setBackendUrl(url: String) {
        val normalized = url.trim().trimEnd('/')
        save(K.BACKEND, normalized)
        currentBackendUrl = normalized
    }
    suspend fun setTheme(v: String) = save(K.THEME, v)
    suspend fun setAccent(v: String) = save(K.ACCENT, v)
    suspend fun setCustomAccent(argb: Int) = save(K.CUSTOM_ACCENT, argb)
    suspend fun setDynamic(v: Boolean) = save(K.DYNAMIC, v)
    suspend fun setGlass(v: Float) = save(K.GLASS, v)
    suspend fun setTransparency(v: Float) = save(K.TRANSPARENCY, v)
    suspend fun setBlur(v: Float) = save(K.BLUR, v)
    suspend fun setBorder(v: Float) = save(K.BORDER, v)
    suspend fun setAnimation(v: Float) = save(K.ANIM, v)
    suspend fun setReducedMotion(v: Boolean) = save(K.REDUCED, v)
    suspend fun setSmoothTransitions(v: Boolean) = save(K.SMOOTH, v)
    suspend fun setArtworkAnimation(v: Boolean) = save(K.ART_ANIM, v)
    suspend fun setGlassAnimation(v: Boolean) = save(K.GLASS_ANIM, v)
    suspend fun setCompact(v: Boolean) = save(K.COMPACT, v)
    suspend fun setRoundedArtwork(v: Boolean) = save(K.ROUNDED, v)
    suspend fun setDensity(v: Float) = save(K.DENSITY, v)
    suspend fun setGapless(v: Boolean) = save(K.GAPLESS, v)
    suspend fun setCrossfade(v: Int) = save(K.CROSSFADE, v)
    suspend fun setNormalization(v: Boolean) = save(K.NORMALIZATION, v)
    suspend fun setAudioQuality(v: String) = save(K.QUALITY, v)
    suspend fun setEqualizer(v: Boolean) = save(K.EQ, v)
    suspend fun setEqualizerPreset(v: Int) = save(K.EQ_PRESET, v)
    suspend fun setBassBoost(v: Boolean) = save(K.BASS, v)
    suspend fun setBassStrength(v: Int) = save(K.BASS_STRENGTH, v)
    suspend fun setPlaybackBehavior(v: String) = save(K.PLAYBACK, v)
    suspend fun setDownloadLocation(v: String) = save(K.DOWNLOAD_LOC, v)
    suspend fun setOfflineOnly(v: Boolean) = save(K.OFFLINE, v)
    suspend fun setDownloadQuality(v: String) = save(K.DOWNLOAD_QUALITY, v)
    suspend fun setLyricsEnabled(v: Boolean) = save(K.LYRICS, v)
    suspend fun setLyricsProvider(v: String) = save(K.LYRICS_PROVIDER, v)
    suspend fun setLyricsAutoScroll(v: Boolean) = save(K.LYRICS_AUTOSCROLL, v)
}
