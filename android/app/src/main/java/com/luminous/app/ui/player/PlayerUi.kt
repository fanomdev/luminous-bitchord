package com.luminous.app.ui.player

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import com.luminous.app.domain.model.Track
import com.luminous.app.ui.components.ArtworkImage
import com.luminous.app.ui.lyrics.LyricsScreen
import com.luminous.app.ui.lyrics.LyricsViewModel
import com.luminous.app.ui.theme.LuminousColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL

@Composable
internal fun rememberArtworkColor(url: String): Color {
    var color by remember(url) { mutableStateOf(LuminousColors.Violet) }
    LaunchedEffect(url) {
        if (url.isBlank()) return@LaunchedEffect
        val extracted = withContext(Dispatchers.IO) {
            try {
                val bitmap = URL(url).openStream().use { BitmapFactory.decodeStream(it) }
                bitmap?.let {
                    val palette = Palette.from(it).generate()
                    Color(palette.getDominantColor(0xFF2A1B45.toInt()))
                }
            } catch (_: Exception) {
                null
            }
        }
        if (extracted != null) color = extracted
    }
    return color
}

@Composable
fun MiniPlayer(state: PlayerUiState, viewModel: PlayerViewModel, modifier: Modifier = Modifier) {
    val track = state.track ?: return
    val accent = rememberArtworkColor(track.artworkUrl)
    com.luminous.app.ui.theme.AppGlass(
        corner = 18.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .pointerInput(Unit) {
                detectVerticalDragGestures { _, dragAmount ->
                    if (dragAmount < -6) viewModel.expand(true)
                }
            }
            .clickable { viewModel.expand(true) },
    ) {
    Column(Modifier.fillMaxWidth().background(LuminousColors.SurfaceElevated.copy(alpha = 0.55f))) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            ArtworkImage(track.artworkUrl, Modifier.size(42.dp), radius = 9.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(track.title, style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 1)
                Text(track.artist, style = MaterialTheme.typography.bodySmall, color = LuminousColors.TextSecondary, maxLines = 1)
            }
            IconButton(onClick = { viewModel.togglePlay() }) {
                Icon(
                    if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    null, tint = accent,
                )
            }
            IconButton(onClick = { viewModel.next() }) {
                Icon(Icons.Rounded.SkipNext, null, tint = Color.White)
            }
        }
        val progress = if (state.duration > 0) state.position.toFloat() / state.duration else 0f
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(2.dp),
            color = accent,
            trackColor = Color.Transparent,
        )
    }
    }
}

@Composable
fun FullPlayer(
    state: PlayerUiState,
    viewModel: PlayerViewModel,
    lyricsViewModel: LyricsViewModel,
    lyricsEnabled: Boolean,
    autoScroll: Boolean,
    visible: Boolean = true,
) {
    val track = state.track ?: return
    val accent = rememberArtworkColor(track.artworkUrl)
    var showLyrics by remember { mutableStateOf(false) }
    LaunchedEffect(track.id) {
        if (lyricsEnabled) lyricsViewModel.load(track)
    }

    AnimatedVisibility(
        visible = true,
        enter = slideInVertically { it / 2 } +
            androidx.compose.animation.fadeIn(animationSpec = androidx.compose.animation.core.tween(260)) +
            androidx.compose.animation.scaleIn(initialScale = 0.94f),
        exit = slideOutVertically { it / 2 } +
            androidx.compose.animation.fadeOut(animationSpec = androidx.compose.animation.core.tween(200)),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(accent.copy(alpha = 0.55f), LuminousColors.Background, LuminousColors.Background)
                    )
                )
                .pointerInput(Unit) {
                    detectVerticalDragGestures { _, dragAmount ->
                        if (dragAmount > 8) viewModel.expand(false)
                    }
                },
        ) {
            // Genuine blurred artwork backdrop, crossfading when the track changes.
            androidx.compose.animation.AnimatedContent(
                targetState = track.id,
                transitionSpec = {
                    androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(420)) togetherWith
                        androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(320))
                },
                label = "playerBackdrop",
            ) {
                if (track.artworkUrl.isNotBlank()) {
                    coil.compose.AsyncImage(
                        model = track.artworkUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                            .blur(36.dp)
                            .background(accent.copy(alpha = 0.35f)),
                    )
                }
            }
            Box(Modifier.fillMaxSize().background(accent.copy(alpha = 0.18f)))
            Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { viewModel.expand(false) }) {
                        Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("NOW PLAYING", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
                        Text(track.sourceLabel, style = MaterialTheme.typography.labelMedium, color = accent)
                    }
                    if (lyricsEnabled) {
                        IconButton(onClick = { showLyrics = !showLyrics }) {
                            Icon(Icons.Rounded.Lyrics, null, tint = if (showLyrics) accent else Color.White)
                        }
                    }
                }

                state.notice?.let { message ->
                    androidx.compose.runtime.LaunchedEffect(message) {
                        kotlinx.coroutines.delay(2600)
                        viewModel.clearNotice()
                    }
                    androidx.compose.animation.AnimatedVisibility(visible = true) {
                        com.luminous.app.ui.theme.AppGlass(corner = 14.dp, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                message,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }

                Spacer(Modifier.height(28.dp))

                androidx.compose.animation.AnimatedContent(
                    targetState = showLyrics,
                    transitionSpec = {
                        (androidx.compose.animation.slideInHorizontally { it / 6 } +
                            androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(300))) togetherWith
                            (androidx.compose.animation.slideOutHorizontally { -it / 6 } +
                                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(220)))
                    },
                    label = "lyricsTransition",
                ) { lyricsOpen ->
                    if (lyricsOpen) {
                        val lyricsState by lyricsViewModel.state.collectAsState()
                        LyricsScreen(
                            state = lyricsState,
                            positionMs = state.position,
                            autoScroll = autoScroll,
                            onSelect = { lyricsViewModel.select(it) },
                            onRetry = { lyricsViewModel.load(track, force = true) },
                            onClose = { showLyrics = false },
                            currentLineIndex = { lyricsViewModel.currentLineIndex(it) },
                        )
                    } else {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            androidx.compose.animation.AnimatedContent(
                                targetState = track.id,
                                transitionSpec = {
                                    (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(360)) +
                                        androidx.compose.animation.scaleIn(initialScale = 0.88f)) togetherWith
                                        (androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(240)) +
                                            androidx.compose.animation.scaleOut(targetScale = 0.95f))
                                },
                                label = "artworkPop",
                            ) {
                                ArtworkImage(
                                    track.artworkUrl,
                                    Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(28.dp)),
                                    radius = 28.dp,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(track.title, style = MaterialTheme.typography.headlineMedium, color = Color.White, maxLines = 2)
                        Spacer(Modifier.height(4.dp))
                        Text(track.artist, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.75f))
                    }
                    IconButton(onClick = { /* favorites for remote tracks are not persisted */ }) {
                        Icon(Icons.Rounded.FavoriteBorder, null, tint = Color.White.copy(alpha = 0.8f))
                    }
                }

                if (!track.canPlay) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Metadata only — this provider does not supply authorized playback here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.6f),
                    )
                }

                Spacer(Modifier.height(18.dp))

                var sliderPosition by remember(state.position) { mutableStateOf(state.position.toFloat()) }
                Slider(
                    value = sliderPosition.coerceIn(0f, state.duration.coerceAtLeast(1).toFloat()),
                    onValueChange = { sliderPosition = it },
                    onValueChangeFinished = { viewModel.seek(sliderPosition.toLong()) },
                    valueRange = 0f..state.duration.coerceAtLeast(1).toFloat(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatTime(state.position), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
                    Text(formatTime(state.duration), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
                }

                Spacer(Modifier.height(12.dp))

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { viewModel.cycleShuffle() }) {
                        Icon(
                            Icons.Rounded.Shuffle, null,
                            tint = if (state.shuffle) accent else Color.White.copy(alpha = 0.7f),
                        )
                    }
                    IconButton(onClick = { viewModel.previous() }) {
                        Icon(Icons.Rounded.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(38.dp))
                    }
                    IconButton(onClick = { viewModel.togglePlay() }) {
                        Box(
                            Modifier.size(68.dp).clip(RoundedCornerShape(50)).background(accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.animation.AnimatedContent(
                                targetState = state.isPlaying,
                                transitionSpec = {
                                    (androidx.compose.animation.scaleIn(initialScale = 0.6f) +
                                        androidx.compose.animation.fadeIn()) togetherWith
                                        (androidx.compose.animation.scaleOut(targetScale = 0.6f) +
                                            androidx.compose.animation.fadeOut())
                                },
                                label = "playIcon",
                            ) { playing ->
                                Icon(
                                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    null, tint = Color.Black, modifier = Modifier.size(36.dp),
                                )
                            }
                        }
                    }
                    IconButton(onClick = { viewModel.next() }) {
                        Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(38.dp))
                    }
                    IconButton(onClick = { viewModel.cycleRepeat() }) {
                        Box {
                            Icon(
                                Icons.Rounded.Repeat,
                                null,
                                tint = if (state.repeatMode != androidx.media3.common.Player.REPEAT_MODE_OFF)
                                    accent else Color.White.copy(alpha = 0.7f),
                            )
                            if (state.repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) {
                                Text(
                                    "1",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accent,
                                    modifier = Modifier.align(Alignment.Center),
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Icon(Icons.Rounded.QueueMusic, null, tint = Color.White.copy(alpha = 0.7f))
                    Text("Queue: ${state.queue.size}", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val total = ms / 1000
    return "%d:%02d".format(total / 60, total % 60)
}

