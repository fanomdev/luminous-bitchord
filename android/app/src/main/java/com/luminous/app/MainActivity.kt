package com.luminous.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luminous.app.data.local.RecentTrackEntity
import com.luminous.app.data.settings.AppSettings
import com.luminous.app.domain.model.ExploreItem
import com.luminous.app.domain.model.Track
import com.luminous.app.playback.PlayerController
import com.luminous.app.ui.explore.ExploreScreen
import com.luminous.app.ui.explore.ExploreViewModel
import com.luminous.app.ui.home.HomeScreen
import com.luminous.app.ui.home.HomeViewModel
import com.luminous.app.ui.library.LibraryScreen
import com.luminous.app.ui.library.LibraryViewModel
import com.luminous.app.ui.navigation.LuminousBottomBar
import com.luminous.app.ui.player.FullPlayer
import com.luminous.app.ui.player.MiniPlayer
import com.luminous.app.ui.player.PlayerViewModel
import com.luminous.app.ui.search.SearchScreen
import com.luminous.app.ui.search.SearchViewModel
import com.luminous.app.ui.settings.SettingsScreen
import com.luminous.app.ui.settings.SettingsViewModel
import com.luminous.app.ui.theme.LuminousTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val notifyPermission = registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { /* controls remain usable without notification permission */ }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val container = (application as LuminousApp).container
        PlayerController.connect(this)

        setContent {
            val settingsState by remember { container.settings }.settings.collectAsState(
                initial = com.luminous.app.data.settings.AppSettings()
            )

            LuminousTheme(
                themeMode = settingsState.themeMode,
                accent = settingsState.accent,
                dynamicColor = settingsState.dynamicColor,
                customAccentArgb = settingsState.customAccentArgb,
            ) {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.luminous.app.ui.theme.LocalAppSettings provides settingsState,
                ) {
                    LuminousAppUi(container = container, settings = settingsState)
                }
            }
        }
    }
}

@Composable
private fun LuminousAppUi(container: AppContainer, settings: AppSettings) {
    var tab by remember { mutableStateOf("home") }

    val playerViewModel: PlayerViewModel = viewModel()
    val playerState by playerViewModel.uiState.collectAsState()

    val searchViewModel: SearchViewModel = viewModel(
        factory = SearchViewModel.Factory(container.music, container.historyDao, container.settings)
    )
    val homeViewModel: HomeViewModel = viewModel(
        factory = object : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                HomeViewModel(container.music, container.library, container.settings, container.recentDao) as T
        }
    )
    val exploreViewModel: ExploreViewModel = viewModel(
        factory = object : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                ExploreViewModel(container.music, container.settings) as T
        }
    )
    val libraryViewModel: LibraryViewModel = viewModel(
        factory = LibraryViewModel.Factory(container.library, container.playlistDao)
    )
    val settingsViewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(container.settings, container.music)
    )
    val lyricsViewModel: com.luminous.app.ui.lyrics.LyricsViewModel = viewModel(
        factory = com.luminous.app.ui.lyrics.LyricsViewModel.Factory(container.lyrics, container.settings)
    )

    fun play(tracks: List<Track>, index: Int) {
        playerViewModel.setQueue(tracks)
        if (tracks.none { it.canPlay }) {
            playerViewModel.notify("This track has no authorized audio here. Import music in Downloads to play it offline.")
        } else {
            playerViewModel.clearNotice()
            PlayerController.playQueue(tracks, index)
        }
        val track = tracks.getOrNull(index) ?: return
        if (!track.isLocal) {
            CoroutineScope(Dispatchers.IO).launch {
                container.recentDao.add(
                    RecentTrackEntity(
                        id = track.id,
                        title = track.title,
                        artist = track.artist,
                        artworkUrl = track.artworkUrl,
                        sourceUrl = track.sourceUrls.values.firstOrNull().orEmpty(),
                    )
                )
            }
        } else {
            CoroutineScope(Dispatchers.IO).launch { container.library.markPlayed(track.localUri) }
        }
        playerViewModel.expand(true)
    }

    fun searchFor(query: String) {
        searchViewModel.submit(query)
        tab = "search"
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                Column {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = playerState.track != null,
                        enter = androidx.compose.animation.slideInVertically(
                            initialOffsetY = { it },
                            animationSpec = androidx.compose.animation.core.spring(
                                dampingRatio = 0.62f, stiffness = 320f,
                            ),
                        ) + androidx.compose.animation.fadeIn() +
                            androidx.compose.animation.scaleIn(initialScale = 0.82f),
                        exit = androidx.compose.animation.slideOutVertically(targetOffsetY = { it }) +
                            androidx.compose.animation.fadeOut(),
                    ) {
                        androidx.compose.animation.AnimatedContent(
                            targetState = playerState.track?.id,
                            transitionSpec = {
                                androidx.compose.animation.fadeIn(
                                    animationSpec = androidx.compose.animation.core.tween(220),
                                ) + androidx.compose.animation.scaleIn(initialScale = 0.9f) togetherWith
                                    androidx.compose.animation.fadeOut(
                                        animationSpec = androidx.compose.animation.core.tween(160),
                                    )
                            },
                            label = "miniPlayerTrack",
                        ) {
                            MiniPlayer(playerState, playerViewModel)
                        }
                    }
                    LuminousBottomBar(tab) { tab = it }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (tab) {
                    "home" -> HomeScreen(
                        homeViewModel,
                        onSettings = { tab = "settings" },
                        onMood = { searchFor(it) },
                        onChartClick = { item: ExploreItem ->
                            searchFor("${item.title} ${item.artist}".trim())
                        },
                        onTrackClick = { track, list -> play(list, list.indexOf(track).coerceAtLeast(0)) },
                        onImport = { tab = "library" },
                    )
                    "explore" -> ExploreScreen(
                        exploreViewModel,
                        onMood = { searchFor(it) },
                        onChartClick = { item -> searchFor("${item.title} ${item.artist}".trim()) },
                    )
                    "library" -> LibraryScreen(
                        libraryViewModel,
                        onTrackClick = { track, list -> play(list, list.indexOf(track).coerceAtLeast(0)) },
                    )
                    "search" -> SearchScreen(
                        searchViewModel,
                        onTrackClick = { track, list -> play(list, list.indexOf(track).coerceAtLeast(0)) },
                        onDownload = { libraryViewModel.downloadTrack(it) },
                    )
                    "settings" -> SettingsScreen(settingsViewModel, libraryViewModel)
                }
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = playerState.expanded,
            enter = androidx.compose.animation.slideInVertically(
                initialOffsetY = { it },
                animationSpec = androidx.compose.animation.core.spring(
                    dampingRatio = 0.72f, stiffness = 300f,
                ),
            ) + androidx.compose.animation.fadeIn() +
                androidx.compose.animation.scaleIn(initialScale = 0.92f),
            exit = androidx.compose.animation.slideOutVertically(targetOffsetY = { it }) +
                androidx.compose.animation.fadeOut(),
        ) {
            playerState.track?.let { currentTrack ->
                FullPlayer(
                    state = playerState.copy(track = currentTrack),
                    viewModel = playerViewModel,
                    lyricsViewModel = lyricsViewModel,
                    lyricsEnabled = settings.lyricsEnabled,
                    autoScroll = settings.lyricsAutoScroll,
                )
            }
        }
    }
}
