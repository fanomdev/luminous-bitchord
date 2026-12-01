package com.luminous.app.domain.model

/** Provider-agnostic track. Local tracks and remote metadata share one shape. */
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkUrl: String = "",
    val previewUrl: String = "",
    val providers: List<String> = emptyList(),
    val sourceUrls: Map<String, String> = emptyMap(),
    val sourceIds: Map<String, String> = emptyMap(),
    val capabilities: List<String> = emptyList(),
    val explicit: Boolean = false,
    val year: Int? = null,
    val genre: String = "",
    val isLocal: Boolean = false,
    val localUri: String = "",
    val relevance: Double = 0.0,
) {
    /** Metadata is available for every track; real playback needs local audio. */
    val canPlay: Boolean
        get() = isLocal || previewUrl.isNotBlank() ||
            sourceIds["youtube_music"]?.isNotBlank() == true

    val sourceLabel: String
        get() = when {
            isLocal -> "LOCAL"
            providers.size > 1 -> "APPLE + YOUTUBE"
            providers.firstOrNull() == "apple_music" -> "APPLE MUSIC"
            providers.firstOrNull() == "youtube_music" -> "YOUTUBE MUSIC"
            else -> "UNKNOWN"
        }
}

enum class ProviderState { OK, NOT_CONFIGURED, DEGRADED, FAILED, UNKNOWN }

data class ProviderInfo(
    val provider: String,
    val state: ProviderState,
    val message: String,
    val durationMs: Long,
    val resultCount: Int,
)

data class SearchResult(
    val query: String,
    val tracks: List<Track>,
    val providers: List<ProviderInfo>,
    val warnings: List<String>,
    val tookMs: Long,
)

data class ExploreItem(
    val title: String,
    val artist: String,
    val videoId: String,
    val artworkUrl: String,
)
