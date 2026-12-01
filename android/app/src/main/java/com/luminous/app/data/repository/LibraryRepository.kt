package com.luminous.app.data.repository

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.luminous.app.data.local.DownloadDao
import com.luminous.app.data.local.DownloadedTrackEntity
import com.luminous.app.data.local.LibraryDao
import com.luminous.app.data.local.LibraryTrackEntity
import com.luminous.app.data.local.PlaylistDao
import com.luminous.app.domain.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File


class LibraryRepository(
    private val context: Context,
    private val library: LibraryDao,
    private val playlists: PlaylistDao,
    private val downloads: DownloadDao,
) {
    val tracks: Flow<List<Track>> = library.all().map { list -> list.map { it.toDomain() } }
    val favorites: Flow<List<Track>> = library.favorites().map { list -> list.map { it.toDomain() } }
    val recent: Flow<List<Track>> = library.recentlyPlayed().map { list -> list.map { it.toDomain() } }

    fun search(query: String): Flow<List<Track>> =
        library.search(query).map { list -> list.map { it.toDomain() } }

    fun playlistTracks(id: Long): Flow<List<Track>> =
        playlists.tracks(id).map { list -> list.map { it.toDomain() } }

    val downloaded: Flow<List<Track>> = downloads.all().map { list -> list.map { it.toDomain() } }

    /** Copies user-owned audio into app storage so it plays offline. No provider audio is ripped. */
    /** Saves the resolved audio stream of a provider track into the offline library. */
    suspend fun downloadRemote(track: Track): Boolean {
        val videoId = track.sourceIds["youtube_music"] ?: return false
        val url = com.luminous.app.playback.StreamResolver.resolve(videoId) ?: return false
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val dir = File(context.filesDir, "downloads").apply { mkdirs() }
                val id = "remote_${System.currentTimeMillis()}_${kotlin.math.abs(videoId.hashCode())}"
                val file = File(dir, "$id.m4a")
                val request = okhttp3.Request.Builder().url(url).build()
                okhttp3.OkHttpClient().newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext false
                    response.body?.byteStream()?.use { input ->
                        file.outputStream().use { output -> input.copyTo(output) }
                    } ?: return@withContext false
                }
                downloads.put(
                    DownloadedTrackEntity(
                        id = file.absolutePath,
                        path = file.absolutePath,
                        title = track.title,
                        artist = track.artist,
                        album = track.album,
                        durationMs = track.durationMs,
                        sizeBytes = file.length(),
                        artworkUrl = track.artworkUrl,
                    )
                )
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    suspend fun importDownloads(uris: List<Uri>): Int {
        val dir = File(context.filesDir, "downloads").apply { mkdirs() }
        var count = 0
        for (uri in uris) {
            val meta = readMeta(uri)
            val id = "${System.currentTimeMillis()}_${kotlin.math.abs(uri.toString().hashCode())}"
            val extension = when {
                meta.title.contains(".") -> meta.title.substringAfterLast('.').take(5)
                else -> "m4a"
            }
            val file = File(dir, "$id.$extension")
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    file.outputStream().use { output -> input.copyTo(output) }
                } ?: continue
                downloads.put(
                    DownloadedTrackEntity(
                        id = file.absolutePath,
                        path = file.absolutePath,
                        title = meta.title.substringBeforeLast('.'),
                        artist = meta.artist,
                        album = meta.album,
                        durationMs = meta.duration,
                        sizeBytes = file.length(),
                        artworkUrl = readArtwork(uri).orEmpty(),
                    )
                )
                count++
            } catch (_: Exception) {
                if (file.exists()) file.delete()
            }
        }
        return count
    }

    suspend fun removeDownload(id: String, path: String) {
        downloads.delete(id)
        try { File(path).delete() } catch (_: Exception) { }
    }

    private fun DownloadedTrackEntity.toDomain() = Track(
        id = "download:$id",
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        artworkUrl = artworkUrl,
        providers = listOf("local_download"),
        capabilities = listOf("metadata", "artwork", "playback"),
        isLocal = true,
        localUri = "file://$path",
    )

    suspend fun import(uris: List<Uri>): Int {
        var count = 0
        for (uri in uris) {
            val meta = readMeta(uri)
            val art = readArtwork(uri)
            library.insert(
                LibraryTrackEntity(
                    uri = uri.toString(),
                    title = meta.title,
                    artist = meta.artist,
                    album = meta.album,
                    durationMs = meta.duration,
                    artworkUrl = art.orEmpty(),
                )
            )
            count++
        }
        return count
    }

    suspend fun toggleFavorite(uri: String, current: Boolean) =
        library.setFavorite(uri, !current)

    suspend fun clearAll() = library.clearAll()

    suspend fun remove(uri: String) {
        library.get(uri)?.let { library.delete(it) }
    }

    suspend fun markPlayed(uri: String) = library.markPlayed(uri)

    private data class Meta(val title: String, val artist: String, val album: String, val duration: Long)

    private fun readMeta(uri: Uri): Meta {
        val projection = arrayOf(
            OpenableColumns.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
        )
        var meta = Meta(
            title = uri.lastPathSegment ?: "Imported track",
            artist = "Unknown artist",
            album = "",
            duration = 0L,
        )
        try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    fun col(name: String): String? = try {
                        c.getString(c.getColumnIndexOrThrow(name))
                    } catch (_: Exception) {
                        null
                    }
                    val display = col(OpenableColumns.DISPLAY_NAME)?.substringBeforeLast('.')
                    meta = Meta(
                        title = col(MediaStore.Audio.Media.TITLE)?.takeIf { it.isNotBlank() }
                            ?: display ?: meta.title,
                        artist = col(MediaStore.Audio.Media.ARTIST)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                            ?: "Unknown artist",
                        album = col(MediaStore.Audio.Media.ALBUM)?.takeIf { it != "<unknown>" }.orEmpty(),
                        duration = try {
                            c.getLong(c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION))
                        } catch (_: Exception) {
                            0L
                        },
                    )
                }
            }
        } catch (_: Exception) {
            // SAF providers may not expose audio columns; keep filename fallback.
        }
        try {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Some providers do not grant persistable permission; playback still works this session.
        }
        return meta
    }

    private fun readArtwork(uri: Uri): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return try {
            val bitmap: Bitmap = context.contentResolver.loadThumbnail(
                uri, android.util.Size(320, 320), null
            )
            val dir = File(context.filesDir, "local_art").apply { mkdirs() }
            val file = File(dir, "${Math.abs(uri.toString().hashCode())}.jpg")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            Uri.fromFile(file).toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun LibraryTrackEntity.toDomain() = Track(
        id = "local:$uri",
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        artworkUrl = artworkUrl,
        providers = listOf("local"),
        capabilities = listOf("metadata", "artwork", "playback"),
        explicit = false,
        isLocal = true,
        localUri = uri,
    )
}
