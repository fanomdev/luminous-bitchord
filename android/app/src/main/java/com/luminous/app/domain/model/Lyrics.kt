package com.luminous.app.domain.model

data class LyricLine(val timeMs: Long, val text: String)

data class LyricsResult(
    val trackTitle: String,
    val artistName: String,
    val albumName: String,
    val provider: String,
    val lyricsType: String,
    val lyricsContent: String,
    val lines: List<LyricLine>,
    val synced: Boolean,
    val language: String,
    val durationMs: Long,
    val attribution: String,
    val confidence: Double,
    val url: String,
) {
    val displayName: String get() = provider.replace('_', ' ').uppercase()
}

data class LyricsBundle(
    val title: String,
    val artist: String,
    val album: String,
    val results: List<LyricsResult>,
)

data class ProviderStatusInfo(
    val provider: String,
    val state: String,
    val message: String,
)
