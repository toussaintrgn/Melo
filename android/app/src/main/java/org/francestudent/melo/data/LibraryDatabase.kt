package org.francestudent.melo.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import org.francestudent.melo.model.Track
import java.util.UUID

@Entity(tableName = "favorites")
data class Favorite(@PrimaryKey val trackId: String, val addedAt: Long)

@Entity(tableName = "playlists")
data class Playlist(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = "",
    val name: String,
    val updatedAt: Long,
    val createdAt: Long = 0,
    val isPinned: Boolean = false,
    val details: String? = null,
    val folder: String? = null,
    /** File of the cover chosen by the user. The mosaic is used otherwise. */
    val coverPath: String? = null,
    /** Link it was imported from, when it can be read again. */
    val sourceLink: String? = null,
    val autoDownload: Boolean = false,
)

@Entity(
    tableName = "playlist_entries",
    foreignKeys = [
        ForeignKey(Playlist::class, ["id"], ["playlistId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("playlistId")],
)
data class PlaylistEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playlistId: Long,
    val trackId: String,
    val position: Int,
    val addedAt: Long = 0,
)

@Entity(tableName = "history", indices = [Index("playedAt")])
data class HistoryEntry(@PrimaryKey(autoGenerate = true) val id: Long = 0, val trackId: String, val playedAt: Long)

enum class DownloadStatus { Pending, Done, Failed }

@Entity(tableName = "downloads")
data class Download(
    @PrimaryKey val trackId: String,
    val addedAt: Long,
    val status: DownloadStatus = DownloadStatus.Pending,
    /** From 0 to 1. */
    val progress: Float = 0f,
)

data class PlaylistSummary(
    val id: Long,
    val uuid: String,
    val name: String,
    val trackCount: Int,
    /** First four different covers, one per line. */
    val artworks: String?,
    val updatedAt: Long = 0,
    val createdAt: Long = 0,
    val isPinned: Boolean = false,
    val details: String? = null,
    val folder: String? = null,
    val coverPath: String? = null,
    val sourceLink: String? = null,
    val autoDownload: Boolean = false,
) {
    val artworkUrls: List<String> get() = artworks?.lines().orEmpty()
}

data class PlaylistItem(val entryId: Long, val addedAt: Long, @Embedded val track: Track)

data class HistoryItem(val entryId: Long, val playedAt: Long, @Embedded val track: Track)

data class FavoriteWithDate(val addedAt: Long, @Embedded val track: Track)

data class DownloadItem(val status: DownloadStatus, val progress: Float, @Embedded val track: Track)

data class PlayRow(val trackId: String, val playedAt: Long)

private const val PLAYLIST_COLUMNS = """
    playlists.id, playlists.uuid, playlists.name, playlists.updatedAt, playlists.createdAt,
    playlists.isPinned, playlists.details, playlists.folder, playlists.coverPath,
    playlists.sourceLink, playlists.autoDownload,
    (SELECT COUNT(*) FROM playlist_entries WHERE playlistId = playlists.id) AS trackCount,
    (SELECT GROUP_CONCAT(artworkUrl, char(10)) FROM (
        SELECT artworkUrl FROM playlist_entries JOIN tracks ON tracks.id = trackId
        WHERE playlistId = playlists.id AND artworkUrl IS NOT NULL
        GROUP BY artworkUrl ORDER BY MIN(position) LIMIT 4
    )) AS artworks
    FROM playlists
"""

@Dao
interface LibraryDao {
    @Upsert
    suspend fun saveTracks(tracks: List<Track>)

    @Query("SELECT * FROM tracks WHERE id = :id")
    suspend fun track(id: String): Track?

    // Favorites

    @Query("SELECT tracks.* FROM favorites JOIN tracks ON tracks.id = trackId ORDER BY addedAt DESC")
    fun favorites(): Flow<List<Track>>

    @Query("SELECT addedAt, tracks.* FROM favorites JOIN tracks ON tracks.id = trackId ORDER BY addedAt DESC")
    fun favoritesWithDate(): Flow<List<FavoriteWithDate>>

    @Query("SELECT addedAt, tracks.* FROM favorites JOIN tracks ON tracks.id = trackId ORDER BY addedAt DESC")
    suspend fun allFavorites(): List<FavoriteWithDate>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFavorite(favorite: Favorite)

    @Query("DELETE FROM favorites WHERE trackId = :trackId")
    suspend fun deleteFavorite(trackId: String): Int

    @Transaction
    suspend fun toggleFavorite(track: Track, now: Long = System.currentTimeMillis()) {
        if (deleteFavorite(track.id) > 0) return
        saveTracks(listOf(track))
        insertFavorite(Favorite(track.id, now))
    }

    /** Adds the favorite back if it is missing, keeping the original date. */
    @Transaction
    suspend fun restoreFavorite(track: Track, addedAt: Long) {
        saveTracks(listOf(track))
        insertFavorite(Favorite(track.id, addedAt))
    }

    // Playlists

    @Query("SELECT $PLAYLIST_COLUMNS ORDER BY updatedAt DESC, id DESC")
    fun playlists(): Flow<List<PlaylistSummary>>

    @Query("SELECT $PLAYLIST_COLUMNS WHERE playlists.id = :id")
    suspend fun playlist(id: Long): PlaylistSummary?

    @Query("SELECT $PLAYLIST_COLUMNS WHERE playlists.uuid = :uuid")
    suspend fun playlistByUuid(uuid: String): PlaylistSummary?

    @Query(
        """
        SELECT playlist_entries.id AS entryId, playlist_entries.addedAt AS addedAt, tracks.* FROM playlist_entries
        JOIN tracks ON tracks.id = trackId WHERE playlistId = :playlistId ORDER BY position
        """,
    )
    fun playlistItems(playlistId: Long): Flow<List<PlaylistItem>>

    @Insert
    suspend fun insertPlaylist(playlist: Playlist): Long

    @Insert
    suspend fun insertEntries(entries: List<PlaylistEntry>)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_entries WHERE playlistId = :playlistId")
    suspend fun nextPosition(playlistId: Long): Int

    @Query("UPDATE playlists SET updatedAt = :now WHERE id = :id")
    suspend fun touchPlaylist(id: Long, now: Long = System.currentTimeMillis())

    @Query("UPDATE playlists SET name = :name, updatedAt = :now WHERE id = :id")
    suspend fun renamePlaylist(id: Long, name: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE playlists SET details = :details, folder = :folder, coverPath = :coverPath, updatedAt = :now WHERE id = :id")
    suspend fun updatePlaylistOptions(id: Long, details: String?, folder: String?, coverPath: String?, now: Long = System.currentTimeMillis())

    @Query("UPDATE playlists SET folder = :folder, updatedAt = :now WHERE id = :id")
    suspend fun setFolder(id: Long, folder: String?, now: Long = System.currentTimeMillis())

    @Query("UPDATE playlists SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("UPDATE playlists SET sourceLink = :link WHERE id = :id")
    suspend fun setSourceLink(id: Long, link: String?)

    @Query("UPDATE playlists SET autoDownload = :enabled WHERE id = :id")
    suspend fun setAutoDownload(id: Long, enabled: Boolean)

    @Query("SELECT $PLAYLIST_COLUMNS WHERE playlists.autoDownload = 1")
    suspend fun autoDownloadPlaylists(): List<PlaylistSummary>

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query("DELETE FROM playlist_entries WHERE id = :entryId")
    suspend fun deleteEntry(entryId: Long)

    @Query("SELECT * FROM playlist_entries WHERE playlistId = :playlistId ORDER BY position")
    suspend fun entries(playlistId: Long): List<PlaylistEntry>

    @Query("SELECT tracks.* FROM playlist_entries JOIN tracks ON tracks.id = trackId JOIN playlists ON playlists.id = playlistId ORDER BY playlists.updatedAt DESC, playlist_entries.playlistId, position")
    suspend fun savedTracks(): List<Track>

    @Query("UPDATE playlist_entries SET position = :position WHERE id = :entryId")
    suspend fun setPosition(entryId: Long, position: Int)

    @Transaction
    suspend fun createPlaylist(
        name: String,
        tracks: List<Track> = emptyList(),
        now: Long = System.currentTimeMillis(),
        uuid: String = UUID.randomUUID().toString(),
        isPinned: Boolean = false,
        details: String? = null,
        folder: String? = null,
        coverPath: String? = null,
        sourceLink: String? = null,
        createdAt: Long = now,
    ): Long {
        val id = insertPlaylist(
            Playlist(
                uuid = uuid, name = name, updatedAt = now, createdAt = createdAt, isPinned = isPinned,
                details = details, folder = folder, coverPath = coverPath, sourceLink = sourceLink,
            ),
        )
        addToPlaylist(id, tracks, now)
        return id
    }

    @Transaction
    suspend fun addToPlaylist(playlistId: Long, tracks: List<Track>, now: Long = System.currentTimeMillis()) {
        saveTracks(tracks)
        val start = nextPosition(playlistId)
        insertEntries(
            tracks.mapIndexed { index, track ->
                PlaylistEntry(playlistId = playlistId, trackId = track.id, position = start + index, addedAt = now)
            },
        )
        touchPlaylist(playlistId, now)
    }

    /** Swaps an entry with the one before (`step` = -1) or after it (`step` = 1). */
    @Transaction
    suspend fun moveEntry(playlistId: Long, entryId: Long, step: Int) {
        val entries = entries(playlistId)
        val index = entries.indexOfFirst { it.id == entryId }
        val moved = entries.getOrNull(index) ?: return
        val other = entries.getOrNull(index + step) ?: return
        setPosition(moved.id, other.position)
        setPosition(other.id, moved.position)
    }

    /** Moves [entryId] to the place of [targetId], as a drag and drop does. */
    @Transaction
    suspend fun moveEntryTo(playlistId: Long, entryId: Long, targetId: Long) {
        val entries = entries(playlistId).toMutableList()
        val from = entries.indexOfFirst { it.id == entryId }
        if (from < 0) return
        val moved = entries.removeAt(from)
        val to = entries.indexOfFirst { it.id == targetId }
        if (to < 0) return
        entries.add(to, moved)
        entries.forEachIndexed { index, entry -> if (entry.position != index) setPosition(entry.id, index) }
        touchPlaylist(playlistId)
    }

    @Transaction
    suspend fun removeEntries(playlistId: Long, entryIds: Set<Long>) {
        if (entryIds.isEmpty()) return
        for (id in entryIds) deleteEntry(id)
        entries(playlistId).forEachIndexed { index, entry -> if (entry.position != index) setPosition(entry.id, index) }
        touchPlaylist(playlistId)
    }

    /** Entries that repeat an earlier track of the playlist (same id), in playlist order. */
    suspend fun duplicateEntries(playlistId: Long): List<PlaylistEntry> {
        val seen = mutableSetOf<String>()
        return entries(playlistId).filter { !seen.add(it.trackId) }
    }

    /** Removes repeated tracks, keeping the first occurrence. Returns how many were removed. */
    @Transaction
    suspend fun removeDuplicates(playlistId: Long): Int {
        val duplicates = duplicateEntries(playlistId)
        if (duplicates.isEmpty()) return 0
        removeEntries(playlistId, duplicates.map { it.id }.toSet())
        return duplicates.size
    }

    // History

    @Query(
        """
        SELECT history.id AS entryId, playedAt, tracks.* FROM history
        JOIN tracks ON tracks.id = trackId ORDER BY playedAt DESC, history.id DESC LIMIT 300
        """,
    )
    fun history(): Flow<List<HistoryItem>>

    @Query(
        """
        SELECT history.id AS entryId, playedAt, tracks.* FROM history
        JOIN tracks ON tracks.id = trackId ORDER BY playedAt DESC, history.id DESC
        """,
    )
    suspend fun allHistory(): List<HistoryItem>

    @Query("SELECT trackId, playedAt FROM history")
    suspend fun historyRows(): List<PlayRow>

    @Query("SELECT * FROM history ORDER BY playedAt DESC, id DESC LIMIT 1")
    suspend fun lastPlayed(): HistoryEntry?

    @Insert
    suspend fun insertHistory(entry: HistoryEntry)

    @Query("DELETE FROM history WHERE id = :entryId")
    suspend fun deleteHistory(entryId: Long)

    @Query("DELETE FROM history")
    suspend fun clearHistory()

    /** The same track replayed within a minute is not logged twice, as on iOS. */
    @Transaction
    suspend fun recordPlay(track: Track, now: Long = System.currentTimeMillis()) {
        val last = lastPlayed()
        if (last?.trackId == track.id && now - last.playedAt < 60_000) return
        saveTracks(listOf(track))
        insertHistory(HistoryEntry(trackId = track.id, playedAt = now))
    }

    // Downloads

    @Query(
        """
        SELECT status, progress, tracks.* FROM downloads
        JOIN tracks ON tracks.id = trackId ORDER BY addedAt DESC
        """,
    )
    fun downloads(): Flow<List<DownloadItem>>

    @Upsert
    suspend fun saveDownloads(downloads: List<Download>)

    @Query("SELECT trackId FROM downloads WHERE status = 'Done'")
    suspend fun downloadedIds(): List<String>

    /** Returns 0 when the download was removed in the meantime. */
    @Query("UPDATE downloads SET status = :status, progress = :progress WHERE trackId = :trackId")
    suspend fun updateDownload(trackId: String, status: DownloadStatus, progress: Float): Int

    @Query("DELETE FROM downloads WHERE trackId = :trackId")
    suspend fun deleteDownload(trackId: String)
}

/** Adds the playlist options, the entry dates and the UUID of existing playlists. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE playlists ADD COLUMN uuid TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE playlists ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE playlists ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE playlists ADD COLUMN details TEXT")
        db.execSQL("ALTER TABLE playlists ADD COLUMN folder TEXT")
        db.execSQL("ALTER TABLE playlists ADD COLUMN coverPath TEXT")
        db.execSQL("ALTER TABLE playlists ADD COLUMN sourceLink TEXT")
        db.execSQL("ALTER TABLE playlists ADD COLUMN autoDownload INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE playlists SET uuid = lower(hex(randomblob(16))), createdAt = updatedAt")
        db.execSQL("ALTER TABLE playlist_entries ADD COLUMN addedAt INTEGER NOT NULL DEFAULT 0")
    }
}

@Database(
    entities = [
        Track::class, Favorite::class, Playlist::class, PlaylistEntry::class, HistoryEntry::class, Download::class,
    ],
    version = 2,
)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun library(): LibraryDao
}
