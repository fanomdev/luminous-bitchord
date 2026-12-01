package com.luminous.app.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.luminous.app.MainActivity
import com.luminous.app.data.settings.PlaybackPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MediaPlaybackService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var session: MediaSession? = null
    private var fxJob: Job? = null
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudness: LoudnessEnhancer? = null
    private var appliedRevision = -1

    override fun onCreate() {
        super.onCreate()
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        // Remote tracks use a luminous://yt/<videoId> URI. Resolve it lazily on the
        // device at load time: YouTube stream URLs are tied to the requesting IP.
        val resolvingFactory = ResolvingDataSource.Factory(DefaultDataSource.Factory(this)) { spec ->
            val uri = spec.uri
            if (uri.scheme == "luminous" && uri.host == "yt") {
                val videoId = uri.lastPathSegment.orEmpty()
                val resolved = runBlocking(Dispatchers.IO) { StreamResolver.resolve(videoId) }
                if (resolved.isNullOrBlank()) spec else spec.withUri(android.net.Uri.parse(resolved))
            } else {
                spec
            }
        }

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(resolvingFactory))
            .setAudioAttributes(audioAttributes, PlaybackPrefs.playbackBehavior != "continue")
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player!!)
            .setSessionActivity(openApp)
            .build()

        fxJob = CoroutineScope(Dispatchers.Main).launch {
            while (isActive) {
                if (PlaybackPrefs.revision != appliedRevision) {
                    appliedRevision = PlaybackPrefs.revision
                    applyEffects()
                }
                delay(700)
            }
        }
    }

    /** Applies real Android audio effects when the device/source supports them. */
    private fun applyEffects() {
        val sessionId = player?.audioSessionId ?: return
        try {
            if (PlaybackPrefs.equalizerEnabled) {
                if (equalizer == null) equalizer = Equalizer(0, sessionId)
                equalizer?.enabled = true
                val presets = equalizer?.numberOfPresets ?: 0
                if (presets > 0) {
                    equalizer?.usePreset(PlaybackPrefs.equalizerPreset.toShort().coerceAtMost((presets - 1).toShort()))
                }
            } else {
                equalizer?.enabled = false
            }
        } catch (e: Exception) {
            Log.w("LuminousAudio", "Equalizer unavailable: ${e.javaClass.simpleName}")
        }
        try {
            if (PlaybackPrefs.bassBoost) {
                if (bassBoost == null) bassBoost = BassBoost(0, sessionId)
                bassBoost?.enabled = true
                bassBoost?.setStrength(PlaybackPrefs.bassBoostStrength)
            } else {
                bassBoost?.enabled = false
            }
        } catch (e: Exception) {
            Log.w("LuminousAudio", "Bass boost unavailable: ${e.javaClass.simpleName}")
        }
        try {
            if (PlaybackPrefs.normalization) {
                if (loudness == null) loudness = LoudnessEnhancer(sessionId)
                loudness?.enabled = true
            } else {
                loudness?.enabled = false
            }
        } catch (e: Exception) {
            Log.w("LuminousAudio", "Loudness enhancer unavailable: ${e.javaClass.simpleName}")
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        fxJob?.cancel()
        equalizer?.release()
        bassBoost?.release()
        loudness?.release()
        session?.release()
        player?.release()
        session = null
        player = null
        super.onDestroy()
    }
}
