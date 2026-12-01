package com.luminous.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        LibraryTrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        SearchHistoryEntity::class,
        RecentTrackEntity::class,
        LyricsCacheEntity::class,
        DownloadedTrackEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class LuminousDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun recentDao(): RecentDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun downloadDao(): DownloadDao

    companion object {
        @Volatile
        private var instance: LuminousDatabase? = null

        fun get(context: Context): LuminousDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                LuminousDatabase::class.java,
                "luminous.db",
            ).build().also { instance = it }
        }
    }
}
