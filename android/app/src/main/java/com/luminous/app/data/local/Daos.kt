package com.luminous.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {
    @Query("SELECT * FROM library_tracks ORDER BY dateAdded DESC")
    fun all(): Flow<List<LibraryTrackEntity>>

    @Query("SELECT * FROM library_tracks WHERE isFavorite = 1 ORDER BY dateAdded DESC")
    fun favorites(): Flow<List<LibraryTrackEntity>>

    @Query("SELECT * FROM library_tracks ORDER BY lastPlayed DESC LIMIT 12")
    fun recentlyPlayed(): Flow<List<LibraryTrackEntity>>

    @Query("SELECT * FROM library_tracks WHERE title LIKE '%' || :q || '%' OR artist LIKE '%' || :q || '%'")
    fun search(q: String): Flow<List<LibraryTrackEntity>>

    @Query("SELECT * FROM library_tracks WHERE uri = :uri")
    suspend fun get(uri: String): LibraryTrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(track: LibraryTrackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tracks: List<LibraryTrackEntity>)

    @Update
    suspend fun update(track: LibraryTrackEntity)

    @Delete
    suspend fun delete(track: LibraryTrackEntity)

    @Query("DELETE FROM library_tracks")
    suspend fun clearAll()

    @Query("UPDATE library_tracks SET isFavorite = :favorite WHERE uri = :uri")
    suspend fun setFavorite(uri: String, favorite: Boolean)

    @Query("UPDATE library_tracks SET playCount = playCount + 1, lastPlayed = :now WHERE uri = :uri")
    suspend fun markPlayed(uri: String, now: Long = System.currentTimeMillis())
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun playlists(): Flow<List<PlaylistEntity>>

    @Query("SELECT t.* FROM library_tracks t INNER JOIN playlist_tracks pt ON t.uri = pt.trackUri WHERE pt.playlistId = :id ORDER BY pt.position")
    fun tracks(id: Long): Flow<List<LibraryTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(playlist: PlaylistEntity): Long

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :id")
    suspend fun clearTracks(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addTrack(link: PlaylistTrackEntity)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :id AND trackUri = :uri")
    suspend fun removeTrack(id: Long, uri: String)

    @Transaction
    suspend fun replaceTracks(id: Long, uris: List<String>) {
        clearTracks(id)
        uris.forEachIndexed { index, uri -> addTrack(PlaylistTrackEntity(id, uri, index)) }
    }
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY timestamp DESC LIMIT 12")
    fun recent(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun delete(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clear()
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloaded_tracks ORDER BY dateAdded DESC")
    fun all(): Flow<List<DownloadedTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(track: DownloadedTrackEntity)

    @Query("DELETE FROM downloaded_tracks WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface LyricsDao {
    @Query("SELECT * FROM lyrics_cache WHERE key = :key")
    suspend fun get(key: String): LyricsCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: LyricsCacheEntity)

    @Query("DELETE FROM lyrics_cache WHERE timestamp < :before")
    suspend fun evictOld(before: Long)

    @Query("SELECT COUNT(*) FROM lyrics_cache")
    suspend fun count(): Int
}

@Dao
interface RecentDao {
    @Query("SELECT * FROM recent_tracks ORDER BY timestamp DESC LIMIT 12")
    fun recent(): Flow<List<RecentTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(track: RecentTrackEntity)
}
