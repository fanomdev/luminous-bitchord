package com.luminous.app.data.remote

import com.luminous.app.domain.model.ExploreItem
import com.luminous.app.domain.model.LyricLine
import com.luminous.app.domain.model.LyricsBundle
import com.luminous.app.domain.model.LyricsResult
import com.luminous.app.domain.model.ProviderInfo
import com.luminous.app.domain.model.ProviderState
import com.luminous.app.domain.model.SearchResult
import com.luminous.app.domain.model.Track

fun TrackDto.toDomain(): Track = Track(
    id = id.orEmpty(),
    title = title ?: "Untitled",
    artist = artist ?: "Unknown artist",
    album = album.orEmpty(),
    durationMs = durationMs ?: 0L,
    artworkUrl = artworkUrl.orEmpty(),
    previewUrl = previewUrl.orEmpty(),
    providers = providers.orEmpty(),
    sourceUrls = sources.orEmpty().mapNotNull { src ->
        src.provider?.let { it to (src.url.orEmpty()) }
    }.toMap(),
    sourceIds = sources.orEmpty().mapNotNull { src ->
        src.provider?.let { it to (src.sourceId.orEmpty()) }
    }.toMap(),
    capabilities = sources.orEmpty().flatMap { it.capabilities.orEmpty() }.distinct(),
    explicit = explicit == true,
    year = year,
    genre = genre.orEmpty(),
    relevance = relevance ?: 0.0,
)

fun ProviderDto.toDomain(): ProviderInfo = ProviderInfo(
    provider = provider ?: "unknown",
    state = when (state) {
        "ok" -> ProviderState.OK
        "not_configured" -> ProviderState.NOT_CONFIGURED
        "degraded" -> ProviderState.DEGRADED
        "failed" -> ProviderState.FAILED
        else -> ProviderState.UNKNOWN
    },
    message = message.orEmpty(),
    durationMs = durationMs ?: 0L,
    resultCount = resultCount ?: 0,
)

fun SearchDto.toDomain(): SearchResult = SearchResult(
    query = query.orEmpty(),
    tracks = tracks.orEmpty().map { it.toDomain() },
    providers = providers.orEmpty().map { it.toDomain() },
    warnings = warnings.orEmpty(),
    tookMs = tookMs ?: 0L,
)

fun LyricsDto.toDomain(): LyricsBundle = LyricsBundle(
    title = title.orEmpty(),
    artist = artist.orEmpty(),
    album = album.orEmpty(),
    results = results.orEmpty().map { r ->
        LyricsResult(
            trackTitle = r.trackTitle.orEmpty(),
            artistName = r.artistName.orEmpty(),
            albumName = r.albumName.orEmpty(),
            provider = r.provider.orEmpty(),
            lyricsType = r.lyricsType.orEmpty(),
            lyricsContent = r.lyricsContent.orEmpty(),
            lines = r.lines.orEmpty().map { LyricLine(it.timeMs ?: 0L, it.text.orEmpty()) },
            synced = r.synced == true,
            language = r.language.orEmpty(),
            durationMs = r.durationMs ?: 0L,
            attribution = r.attribution.orEmpty(),
            confidence = r.confidence ?: 0.0,
            url = r.url.orEmpty(),
        )
    },
)

fun ExploreItemDto.toDomain(): ExploreItem = ExploreItem(
    title = title ?: "Untitled",
    artist = artist.orEmpty(),
    videoId = videoId.orEmpty(),
    artworkUrl = artwork.orEmpty(),
)
