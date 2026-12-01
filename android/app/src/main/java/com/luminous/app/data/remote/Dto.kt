package com.luminous.app.data.remote

import com.squareup.moshi.Json

data class SourceDto(
    @Json(name = "provider") val provider: String? = null,
    @Json(name = "source_id") val sourceId: String? = null,
    @Json(name = "url") val url: String? = null,
    @Json(name = "capabilities") val capabilities: List<String>? = null,
)

data class TrackDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "title") val title: String? = null,
    @Json(name = "artist") val artist: String? = null,
    @Json(name = "album") val album: String? = null,
    @Json(name = "duration_ms") val durationMs: Long? = null,
    @Json(name = "artwork_url") val artworkUrl: String? = null,
    @Json(name = "preview_url") val previewUrl: String? = null,
    @Json(name = "providers") val providers: List<String>? = null,
    @Json(name = "sources") val sources: List<SourceDto>? = null,
    @Json(name = "explicit") val explicit: Boolean? = null,
    @Json(name = "year") val year: Int? = null,
    @Json(name = "genre") val genre: String? = null,
    @Json(name = "relevance") val relevance: Double? = null,
)

data class ProviderDto(
    @Json(name = "provider") val provider: String? = null,
    @Json(name = "state") val state: String? = null,
    @Json(name = "message") val message: String? = null,
    @Json(name = "duration_ms") val durationMs: Long? = null,
    @Json(name = "result_count") val resultCount: Int? = null,
)

data class SearchDto(
    @Json(name = "query") val query: String? = null,
    @Json(name = "tracks") val tracks: List<TrackDto>? = null,
    @Json(name = "providers") val providers: List<ProviderDto>? = null,
    @Json(name = "warnings") val warnings: List<String>? = null,
    @Json(name = "took_ms") val tookMs: Long? = null,
    @Json(name = "returned") val returned: Int? = null,
)

data class HealthDto(
    @Json(name = "status") val status: String? = null,
    @Json(name = "version") val version: String? = null,
    @Json(name = "providers") val providers: List<ProviderDto>? = null,
)

data class ExploreDto(
    @Json(name = "source") val source: String? = null,
    @Json(name = "items") val items: List<ExploreItemDto>? = null,
    @Json(name = "error") val error: String? = null,
)

data class LyricLineDto(
    @Json(name = "time_ms") val timeMs: Long? = null,
    @Json(name = "text") val text: String? = null,
)

data class LyricsResultDto(
    @Json(name = "track_title") val trackTitle: String? = null,
    @Json(name = "artist_name") val artistName: String? = null,
    @Json(name = "album_name") val albumName: String? = null,
    @Json(name = "provider") val provider: String? = null,
    @Json(name = "lyrics_type") val lyricsType: String? = null,
    @Json(name = "lyrics_content") val lyricsContent: String? = null,
    @Json(name = "lines") val lines: List<LyricLineDto>? = null,
    @Json(name = "synced") val synced: Boolean? = null,
    @Json(name = "language") val language: String? = null,
    @Json(name = "duration_ms") val durationMs: Long? = null,
    @Json(name = "attribution") val attribution: String? = null,
    @Json(name = "confidence") val confidence: Double? = null,
    @Json(name = "url") val url: String? = null,
)

data class LyricsDto(
    @Json(name = "track_title") val title: String? = null,
    @Json(name = "artist_name") val artist: String? = null,
    @Json(name = "album_name") val album: String? = null,
    @Json(name = "results") val results: List<LyricsResultDto>? = null,
    @Json(name = "error") val error: String? = null,
)

data class ProvidersStatusDto(
    @Json(name = "runtime") val runtime: String? = null,
    @Json(name = "apple_configured") val appleConfigured: Boolean? = null,
    @Json(name = "musixmatch_configured") val musixmatchConfigured: Boolean? = null,
    @Json(name = "genius_configured") val geniusConfigured: Boolean? = null,
    @Json(name = "youtube_enabled") val youtubeEnabled: Boolean? = null,
    @Json(name = "timestamp") val timestamp: String? = null,
)

data class ExploreItemDto(
    @Json(name = "title") val title: String? = null,
    @Json(name = "artists") val artist: String? = null,
    @Json(name = "video_id") val videoId: String? = null,
    @Json(name = "artwork") val artwork: String? = null,
)
