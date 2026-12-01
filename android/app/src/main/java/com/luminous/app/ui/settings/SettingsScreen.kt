package com.luminous.app.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luminous.app.data.settings.AppSettings
import com.luminous.app.ui.library.LibraryViewModel
import com.luminous.app.ui.theme.AppGlass
import com.luminous.app.ui.theme.LuminousColors
import java.io.File

@Composable
fun SettingsScreen(viewModel: SettingsViewModel, libraryViewModel: LibraryViewModel) {
    val state by viewModel.uiState.collectAsState()
    val libraryState by libraryViewModel.uiState.collectAsState()
    val context = LocalContext.current
    var urlInput by remember(state.settings.backendUrl) { mutableStateOf(state.settings.backendUrl) }
    var expanded by remember { mutableStateOf("connection") }

    fun toggle(section: String) { expanded = if (expanded == section) "" else section }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Text(
                "Settings",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            )
        }

        item {
            androidx.compose.animation.AnimatedVisibility(
                visible = state.lastChange != null,
                enter = androidx.compose.animation.fadeIn() +
                    androidx.compose.animation.slideInVertically { -it / 2 },
                exit = androidx.compose.animation.fadeOut(),
            ) {
                state.lastChange?.let { message ->
                    androidx.compose.runtime.LaunchedEffect(message) {
                        kotlinx.coroutines.delay(1400)
                        viewModel.clearChange()
                    }
                    AppGlass(corner = 16.dp, modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                        Text(
                            "✓ $message",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }

        // ---------------- Connection + diagnostics ----------------
        item {
            SectionHeaderButton("Backend & diagnostics", expanded == "connection") { toggle("connection") }
            AnimatedVisibility(
                visible = expanded == "connection",
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                AppGlass(corner = 20.dp, modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            label = { Text("Backend base URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Default is the deployed HTTPS Worker. For a local backend use http://10.0.2.2:8000 (emulator) or your PC's LAN IP.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { viewModel.setBackendUrl(urlInput) }) { Text("Save") }
                            Button(onClick = { viewModel.testConnection() }, enabled = !state.checking) {
                                Text(if (state.checking) "Checking…" else "Test connection")
                            }
                            TextButton(onClick = { viewModel.runDiagnostics() }) { Text("Diagnostics") }
                        }
                        state.connection?.let {
                            Spacer(Modifier.height(10.dp))
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Spacer(Modifier.height(8.dp))
                        DiagnosticLine("Provider status", state.providerStatus)
                        DiagnosticLine("Last success", state.lastSuccess)
                        DiagnosticLine("Last error", state.lastError)
                        DiagnosticLine("Response time", "${state.responseMs} ms")
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        // ---------------- Appearance ----------------
        item {
            SectionHeaderButton("Appearance", expanded == "appearance") { toggle("appearance") }
            AnimatedVisibility(visible = expanded == "appearance", enter = expandVertically(), exit = shrinkVertically()) {
                AppGlass(corner = 20.dp, modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        SubLabel("Theme")
                        Segmented(listOf("system", "dark", "light", "amoled"), state.settings.themeMode) { viewModel.setTheme(it) }
                        Spacer(Modifier.height(12.dp))

                        SubLabel("Accent")
                        val accents = mapOf(
                            "purple" to LuminousColors.Purple, "violet" to LuminousColors.Violet,
                            "blue" to LuminousColors.Blue, "cyan" to LuminousColors.Cyan,
                            "green" to LuminousColors.Green, "pink" to LuminousColors.Pink,
                            "red" to LuminousColors.Red,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            accents.forEach { (name, color) ->
                                Swatch(color, state.settings.accent == name) { viewModel.setAccent(name) }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Custom accent", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf(0xFFFFD166.toInt(), 0xFF00E5FF.toInt(), 0xFFFF5252.toInt(), 0xFF69F0AE.toInt()).forEach { argb ->
                                Swatch(Color(argb), state.settings.accent == "custom" && state.settings.customAccentArgb == argb) {
                                    viewModel.setCustomAccent(argb)
                                    viewModel.setAccent("custom")
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))

                        ToggleRow("System accent colors", state.settings.dynamicColor) { viewModel.setDynamic(it) }
                        ToggleRow("Reduced motion", state.settings.reducedMotion) { viewModel.setReducedMotion(it) }
                        ToggleRow("Smooth transitions", state.settings.smoothTransitions) { viewModel.setSmooth(it) }
                        ToggleRow("Artwork animation", state.settings.artworkAnimation) { viewModel.setArtworkAnimation(it) }
                        ToggleRow("Glass animation", state.settings.glassAnimation) { viewModel.setGlassAnimation(it) }
                        ToggleRow("Compact layout", state.settings.compactLayout) { viewModel.setCompact(it) }
                        ToggleRow("Rounded artwork", state.settings.roundedArtwork) { viewModel.setRounded(it) }
                        Spacer(Modifier.height(8.dp))

                        SliderRow("Glass intensity", state.settings.glassIntensity) { viewModel.setGlass(it) }
                        SliderRow("Transparency", state.settings.transparency) { viewModel.setTransparency(it) }
                        SliderRow("Blur intensity", state.settings.blurIntensity) { viewModel.setBlur(it) }
                        SliderRow("Border brightness", state.settings.borderBrightness) { viewModel.setBorder(it) }
                        SliderRow("Animation intensity", state.settings.animationIntensity) { viewModel.setAnimation(it) }
                        SliderRow(
                            "Interface density", state.settings.interfaceDensity, 0.85f..1.15f,
                        ) { viewModel.setDensity(it) }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        // ---------------- Sound ----------------
        item {
            SectionHeaderButton("Sound & playback", expanded == "sound") { toggle("sound") }
            AnimatedVisibility(visible = expanded == "sound", enter = expandVertically(), exit = shrinkVertically()) {
                AppGlass(corner = 20.dp, modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        ToggleRow("Gapless playback", state.settings.gapless) { viewModel.setGapless(it) }
                        SliderRow("Crossfade (ms)", state.settings.crossfadeMs / 12000f, 0f..1f) {
                            viewModel.setCrossfade((it * 12000).toInt())
                        }
                        ToggleRow("Loudness normalization", state.settings.normalization) { viewModel.setNormalization(it) }
                        SubLabel("Audio quality preference")
                        Segmented(listOf("auto", "high", "lossless"), state.settings.audioQuality) { viewModel.setAudioQuality(it) }
                        Text(
                            "A preference only — real quality is reported from verified file metadata, never invented for remote tracks.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))

                        ToggleRow("Equalizer", state.settings.equalizerEnabled) { viewModel.setEqualizer(it) }
                        Segmented(listOf("Flat", "Bass", "Vocal", "Treble"), presetName(state.settings.equalizerPreset)) {
                            viewModel.setEqPreset(presetIndex(it))
                        }
                        ToggleRow("Bass boost", state.settings.bassBoost) { viewModel.setBass(it) }
                        SliderRow("Bass strength", state.settings.bassBoostStrength / 1000f, 0f..1f) {
                            viewModel.setBassStrength((it * 1000).toInt())
                        }
                        SubLabel("When another app takes audio focus")
                        Segmented(listOf("continue", "pause", "stop"), state.settings.playbackBehavior) { viewModel.setPlaybackBehavior(it) }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        // ---------------- Downloads / library ----------------
        item {
            SectionHeaderButton("Downloads & library", expanded == "downloads") { toggle("downloads") }
            AnimatedVisibility(visible = expanded == "downloads", enter = expandVertically(), exit = shrinkVertically()) {
                AppGlass(corner = 20.dp, modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        SubLabel("Storage location for imported art")
                        Segmented(listOf("internal", "external"), state.settings.downloadLocation) { viewModel.setDownloadLocation(it) }
                        ToggleRow("Offline library only", state.settings.offlineOnly) { viewModel.setOfflineOnly(it) }
                        SubLabel("Authorized download quality")
                        Segmented(listOf("standard", "high"), state.settings.downloadQuality) { viewModel.setDownloadQuality(it) }
                        Text(
                            "Provider audio downloads are not offered — no DRM bypass and no unlicensed ripping. Offline playback uses files you import.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        DiagnosticLine("Imported tracks", libraryState.tracks.size.toString())
                        DiagnosticLine("App storage", folderSize(context.filesDir))
                        TextButton(onClick = { libraryViewModel.clearAllImported() }) {
                            Text("Remove all imported references")
                        }
                        Text(
                            "Removes Luminous references only — your source files are not deleted.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        // ---------------- Lyrics ----------------
        item {
            SectionHeaderButton("Lyrics", expanded == "lyrics") { toggle("lyrics") }
            AnimatedVisibility(visible = expanded == "lyrics", enter = expandVertically(), exit = shrinkVertically()) {
                AppGlass(corner = 20.dp, modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        ToggleRow("Show lyrics in player", state.settings.lyricsEnabled) { viewModel.setLyricsEnabled(it) }
                        ToggleRow("Auto-scroll to current line", state.settings.lyricsAutoScroll) { viewModel.setLyricsAutoScroll(it) }
                        SubLabel("Preferred source")
                        Segmented(listOf("auto", "lrclib", "musixmatch", "genius"), state.settings.lyricsProvider) {
                            viewModel.setLyricsProvider(it)
                        }
                        Text(
                            "Sources are queried through the backend. Missing credentials are reported in diagnostics; no lyrics are fabricated.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        item {
            AppGlass(corner = 20.dp, modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Luminous 3.0", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Metadata from Apple Music and YouTube Music through a Cloudflare Worker. " +
                            "Lyrics from LRCLIB / Musixmatch / Genius with attribution. Remote audio is not licensed for playback here; " +
                            "imported local files play through Media3. Every preference above is saved and restored on restart.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

private fun presetName(i: Int) = listOf("Flat", "Bass", "Vocal", "Treble").getOrElse(i) { "Flat" }
private fun presetIndex(name: String) = listOf("Flat", "Bass", "Vocal", "Treble").indexOf(name).coerceAtLeast(0)

private fun folderSize(dir: File): String {
    if (!dir.exists()) return "0 MB"
    val bytes = dir.walkTopDown().filter { it.isFile }.map { it.length() }.sum()
    return "%.1f MB".format(bytes / (1024f * 1024f))
}

@Composable
private fun DiagnosticLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1.4f))
    }
}

@Composable
private fun SectionHeaderButton(title: String, expanded: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 22.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
        Icon(
            if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SubLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text("$label  ${(value * 100).toInt()}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onBackground)
        Slider(value = value.coerceIn(range), onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun Segmented(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            val active = selected == option
            Box(
                Modifier.clip(RoundedCornerShape(14.dp))
                    .background(if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent, RoundedCornerShape(14.dp))
                    .clickable { onSelect(option) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    option.replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Swatch(color: Color, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) color else Color.Transparent, RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(3.dp),
    ) {
        Box(Modifier.size(26.dp).clip(RoundedCornerShape(50)).background(color, RoundedCornerShape(50)))
    }
}
