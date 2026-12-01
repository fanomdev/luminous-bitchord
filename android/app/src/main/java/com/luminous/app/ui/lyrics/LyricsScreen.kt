package com.luminous.app.ui.lyrics

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luminous.app.ui.glass.glassBlur
import com.luminous.app.ui.player.rememberArtworkColor
import com.luminous.app.ui.theme.AppGlass
import kotlinx.coroutines.launch

@Composable
fun LyricsScreen(
    state: LyricsUiState,
    positionMs: Long,
    autoScroll: Boolean,
    onSelect: (Int) -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    currentLineIndex: (Long) -> Int,
) {
    val track = state.track
    val accent = rememberArtworkColor(track?.artworkUrl.orEmpty())
    val result = state.bundle?.results?.getOrNull(state.selected)
    val listState = rememberLazyListState()
    val current = if (result?.synced == true) currentLineIndex(positionMs) else -1

    LaunchedEffect(current, result?.provider) {
        if (autoScroll && current >= 0) {
            launch { listState.animateScrollToItem(current, scrollOffset = -180) }
        }
    }

    Box(Modifier.fillMaxSize()) {
        // Real artwork-derived backdrop, genuinely blurred behind the glass overlay.
        Box(
            Modifier.fillMaxSize()
                .background(
                    Brush.verticalGradient(listOf(accent.copy(alpha = 0.55f), Color(0xFF08080B), Color(0xFF08080B)))
                ),
        )
        Box(
            Modifier.fillMaxSize().background(accent.copy(alpha = 0.10f)).glassBlur(28.dp, enabled = true),
        )

        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, null, tint = Color.White)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("LYRICS", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f))
                    Text(
                        track?.title.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.size(48.dp))
            }

            if (state.bundle != null && state.bundle!!.results.size > 1) {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    state.bundle!!.results.forEachIndexed { index, r ->
                        val chipScale by animateFloatAsState(
                            if (index == state.selected) 1.06f else 1f,
                            label = "sourceChip",
                        )
                        AppGlass(corner = 14.dp, modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .graphicsLayer { scaleX = chipScale; scaleY = chipScale }
                            .clickable { onSelect(index) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)) {
                            Text(
                                r.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (index == state.selected) accent else Color.White.copy(alpha = 0.7f),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            when {
                state.loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = accent)
                    }
                }
                state.error != null -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Lyrics could not be loaded", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Spacer(Modifier.height(8.dp))
                            Text(state.error!!, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center)
                            Spacer(Modifier.height(18.dp))
                            androidx.compose.material3.Button(onClick = onRetry) { Text("Retry") }
                        }
                    }
                }
                result != null && result.synced && result.lines.isNotEmpty() -> {
                    Box(Modifier.fillMaxSize().weight(1f)) {
                        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                            item { Spacer(Modifier.height(90.dp)) }
                            itemsIndexed(result.lines) { index, line ->
                                val active = index == current
                                val color by animateColorAsState(
                                    if (active) Color.White else Color.White.copy(alpha = 0.38f),
                                    label = "lyricColor",
                                )
                                val size by animateFloatAsState(
                                    if (active) 25f else 21f,
                                    label = "lyricSize",
                                )
                                val offsetX by animateDpAsState(
                                    if (active) 8.dp else 0.dp,
                                    label = "lyricOffset",
                                )
                                Row(
                                    Modifier.fillMaxWidth().offset(x = offsetX).padding(vertical = 10.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        Modifier
                                            .width(if (active) 3.dp else 0.dp)
                                            .height(28.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(accent),
                                    )
                                    Spacer(Modifier.width(if (active) 10.dp else 0.dp))
                                    Text(
                                        line.text,
                                        fontSize = size.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                        color = color,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            item { Spacer(Modifier.height(160.dp)) }
                        }
                        if (current >= 3) {
                            IconButton(
                                onClick = {
                                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                                        listState.animateScrollToItem(current, -180)
                                    }
                                },
                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                            ) {
                                AppGlass(corner = 24.dp) {
                                    Icon(Icons.Rounded.ArrowDownward, "Back to current line", tint = Color.White, modifier = Modifier.padding(12.dp))
                                }
                            }
                        }
                    }
                }
                result != null && result.lyricsContent.isNotBlank() -> {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        Spacer(Modifier.height(60.dp))
                        Text(
                            result.lyricsContent,
                            fontSize = 20.sp,
                            lineHeight = 30.sp,
                            color = Color.White.copy(alpha = 0.9f),
                        )
                        Spacer(Modifier.height(120.dp))
                    }
                }
                result?.lyricsType == "link" -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("A link to the lyrics is available", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Spacer(Modifier.height(8.dp))
                            Text(result.url, style = MaterialTheme.typography.bodySmall, color = accent)
                        }
                    }
                }
                else -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("No lyrics found", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "No legitimate lyrics source returned a match for this recording.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.7f),
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(18.dp))
                            androidx.compose.material3.Button(onClick = onRetry) { Text("Retry") }
                        }
                    }
                }
            }

            result?.attribution?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.55f), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
