package com.luminous.app.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import com.luminous.app.domain.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object PlayerController {
    private val _controllerFlow = MutableStateFlow<MediaController?>(null)
    val controllerFlow: StateFlow<MediaController?> = _controllerFlow.asStateFlow()

    val controller: MediaController? get() = _controllerFlow.value

    private var pending: Pair<List<Track>, Int>? = null

    fun connect(context: Context) {
        if (_controllerFlow.value?.isConnected == true) return
        val token = SessionToken(context, ComponentName(context, MediaPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                _controllerFlow.value = future.get()
                pending?.let { (tracks, index) -> playQueue(tracks, index) }
                pending = null
            },
            MoreExecutors.directExecutor(),
        )
    }

    fun disconnect() {
        _controllerFlow.value?.release()
        _controllerFlow.value = null
    }

    fun playQueue(tracks: List<Track>, startIndex: Int) {
        val controller = controller
        if (controller == null || !controller.isConnected) {
            pending = tracks to startIndex
            return
        }
        val playable = tracks.mapIndexedNotNull { index, track ->
            if (track.canPlay) index to track else null
        }
        if (playable.isEmpty()) return
        val originalIndex = startIndex.coerceIn(0, tracks.lastIndex)
        val playableIndex = playable.indexOfFirst { it.first == originalIndex }
            .takeIf { it >= 0 }
            ?: 0
        controller.setMediaItems(playable.map { it.second.toMediaItem() }, playableIndex, 0L)
        controller.prepare()
        controller.play()
    }

    fun playNext(track: Track) {
        val controller = controller ?: return
        if (!track.canPlay) return
        controller.addMediaItem(track.toMediaItem())
    }

    fun next() = withCrossfade { controller?.seekToNext() }
    fun previous() = withCrossfade { controller?.seekToPrevious() }

    /** Real volume crossfade for track changes (0 ms = seamless Media3 transition). */
    private fun withCrossfade(action: () -> Unit) {
        val c = controller ?: return
        val total = com.luminous.app.data.settings.PlaybackPrefs.crossfadeMs
        if (total <= 0) { action(); return }
        val half = (total / 2).coerceAtLeast(40).toLong()
        val fadeOut = android.animation.ValueAnimator.ofFloat(c.volume, 0f).apply {
            duration = half
            addUpdateListener { c.volume = it.animatedValue as Float }
        }
        fadeOut.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                action()
                android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = half
                    addUpdateListener { c.volume = it.animatedValue as Float }
                    start()
                }
            }
        })
        fadeOut.start()
    }

    private fun Track.toMediaItem(): MediaItem {
        val videoId = sourceIds["youtube_music"]
        val uri = when {
            isLocal -> localUri
            !videoId.isNullOrBlank() -> "luminous://yt/$videoId"
            else -> previewUrl
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(artworkUrl.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
            .build()
        return MediaItem.Builder()
            .setUri(uri)
            .setMediaId(id)
            .setMediaMetadata(metadata)
            .build()
    }
}
