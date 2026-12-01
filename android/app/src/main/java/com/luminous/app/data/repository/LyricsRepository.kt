package com.luminous.app.data.repository

import com.luminous.app.data.local.LyricsCacheEntity
import com.luminous.app.data.local.LyricsDao
import com.luminous.app.data.remote.LuminousApi
import com.luminous.app.data.remote.toDomain
import com.luminous.app.domain.model.LyricsBundle
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

class LyricsRepository(private val api: LuminousApi, private val dao: LyricsDao) {
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val adapter = moshi.adapter(LyricsBundle::class.java)

    suspend fun load(
        title: String,
        artist: String,
        album: String = "",
        durationMs: Long = 0L,
        forceRefresh: Boolean = false,
    ): LyricsBundle {
        val key = listOf(title, artist, album, durationMs.toString())
            .joinToString("|") { it.lowercase().trim() }
        if (!forceRefresh) {
            val cached = dao.get(key)
            if (cached != null && System.currentTimeMillis() - cached.timestamp < CACHE_TTL) {
                try {
                    adapter.fromJson(cached.json)?.let { return it }
                } catch (_: Exception) {
                    // Corrupt cache entry: fall through to a fresh request.
                }
            }
        }
        val bundle = api.lyrics(
            title = title,
            artist = artist,
            album = album.takeIf { it.isNotBlank() },
            durationMs = durationMs,
        ).toDomain()
        if (bundle.results.isNotEmpty()) {
            dao.put(LyricsCacheEntity(key, adapter.toJson(bundle)))
            dao.evictOld(System.currentTimeMillis() - CACHE_TTL)
        }
        return bundle
    }

    companion object {
        private const val CACHE_TTL = 6 * 60 * 60 * 1000L
    }
}
