package com.luminous.app

import android.content.Context
import com.luminous.app.data.local.LuminousDatabase
import com.luminous.app.data.remote.ApiClient
import com.luminous.app.data.repository.LibraryRepository
import com.luminous.app.data.repository.LyricsRepository
import com.luminous.app.data.repository.MusicRepository
import com.luminous.app.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    private val db = LuminousDatabase.get(context)
    val settings = SettingsRepository(context)
    val music = MusicRepository(ApiClient.api())
    val lyrics = LyricsRepository(ApiClient.api(), db.lyricsDao())
    val playlistDao = db.playlistDao()
    val library = LibraryRepository(context, db.libraryDao(), playlistDao, db.downloadDao())
    val historyDao = db.searchHistoryDao()
    val recentDao = db.recentDao()

    init {
        ApiClient.configure { settings.currentBackendUrl }
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { settings.seed() }
    }
}
