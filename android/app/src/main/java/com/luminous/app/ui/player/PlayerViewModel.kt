package com.luminous.app.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.luminous.app.domain.model.Track
import com.luminous.app.playback.PlayerController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlayerUiState(
    val track: Track? = null,
    val isPlaying: Boolean = false,
    val position: Long = 0L,
    val duration: Long = 0L,
    val queue: List<Track> = emptyList(),
    val expanded: Boolean = false,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val notice: String? = null,
)

class PlayerViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var currentQueue: List<Track> = emptyList()
    private var listener: Player.Listener? = null

    init {
        viewModelScope.launch {
            PlayerController.controllerFlow.collectLatest { controller ->
                listener?.let { old -> controller?.removeListener(old) }
                listener = null
                if (controller == null) return@collectLatest
                val l = object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) = sync(controller)
                    override fun onIsPlayingChanged(playing: Boolean) = sync(controller)
                    override fun onMediaItemTransition(item: MediaItem?, reason: Int) = sync(controller)
                }
                listener = l
                controller.addListener(l)
                sync(controller)
            }
        }
    }

    fun setQueue(tracks: List<Track>) {
        currentQueue = tracks
    }

    private fun sync(controller: Player) {
        val index = controller.currentMediaItemIndex
        val item = controller.currentMediaItem
        val meta = item?.mediaMetadata
        val track = currentQueue.getOrNull(index) ?: Track(
            id = item?.mediaId ?: "",
            title = meta?.title?.toString().orEmpty().ifBlank { "Unknown title" },
            artist = meta?.artist?.toString().orEmpty().ifBlank { "Unknown artist" },
            album = meta?.albumTitle?.toString().orEmpty(),
            artworkUrl = meta?.artworkUri?.toString().orEmpty(),
            providers = listOf("playback"),
        )
        _uiState.value = PlayerUiState(
            track = track,
            isPlaying = controller.isPlaying,
            position = controller.currentPosition.coerceAtLeast(0),
            duration = controller.duration.takeIf { it != C.TIME_UNSET } ?: 0L,
            queue = currentQueue,
            expanded = _uiState.value.expanded,
            shuffle = controller.shuffleModeEnabled,
            repeatMode = controller.repeatMode,
            notice = _uiState.value.notice,
        )
    }

    fun togglePlay() {
        val c = PlayerController.controller ?: return
        if (c.isPlaying) c.pause() else c.play()
    }

    fun next() = PlayerController.next()
    fun previous() = PlayerController.previous()
    fun seek(ms: Long) { PlayerController.controller?.seekTo(ms) }

    fun cycleShuffle() {
        val c = PlayerController.controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
        sync(c)
    }

    fun cycleRepeat() {
        val c = PlayerController.controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        sync(c)
    }

    fun notify(message: String) = _uiState.update { it.copy(notice = message) }
    fun clearNotice() = _uiState.update { it.copy(notice = null) }

    fun expand(expanded: Boolean) {
        _uiState.update { it.copy(expanded = expanded) }
    }

}
