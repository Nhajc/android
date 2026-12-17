package com.nhajc.android.data.database

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import com.nhajc.android.data.database.model.PlaylistEntity
import com.nhajc.android.data.database.model.PlaylistInfo
import com.nhajc.android.data.database.model.PlaylistSongCrossRef
import com.nhajc.android.data.database.model.PlaylistWithOwner
import com.nhajc.android.data.database.model.SongWithArtists
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM Playlists WHERE id IN (:ids)")
    suspend fun existing(ids: List<Uuid>): List<PlaylistEntity>

    @Transaction
    @Query("SELECT * FROM Playlists WHERE id = :id")
    fun observe(id: Uuid): Flow<PlaylistWithOwner?>

    @Transaction
    @Query(
        """
        SELECT s.* FROM Songs s
        JOIN PlaylistSongs ps ON ps.songId = s.id
        WHERE ps.playlistId = :id
        ORDER BY ps.position
        """
    )
    fun observeSongs(id: Uuid): Flow<List<SongWithArtists>>

    @Transaction
    @Query(
        """
        SELECT * FROM Playlists
        WHERE ownerId = :ownerId AND isRemoteRemoved = 0
        ORDER BY lastActivityAt DESC, id
        """
    )
    fun observeOwned(ownerId: Uuid): Flow<List<PlaylistWithOwner>>

    @Upsert(entity = PlaylistEntity::class)
    suspend fun upsertFromServer(playlists: List<PlaylistInfo>)

    @Query("UPDATE Playlists SET savedAt = NULL, lastActivityAt = NULL")
    suspend fun clearLastActivityAt()

    @Query("UPDATE Playlists SET savedAt = NULL, lastActivityAt = NULL WHERE id = :id")
    suspend fun clearMembership(id: Uuid)

    @Query(
        """
        UPDATE Playlists
        SET savedAt = :time, lastActivityAt = :time, updatedAt = NULL
        WHERE id = :id
        AND savedAt IS NULL
        """
    )
    suspend fun markSaved(id: Uuid, time: Instant)

    @Query("SELECT downloadedAt FROM Playlists WHERE id = :id")
    suspend fun downloadedAt(id: Uuid): Instant?

    @Query("UPDATE Playlists SET downloadedAt = :downloadedAt WHERE id = :id")
    suspend fun setDownloadedAt(id: Uuid, downloadedAt: Instant?)

    @Query("UPDATE Playlists SET downloadedAt = :time WHERE id = :id AND downloadedAt IS NULL")
    suspend fun selectDownload(id: Uuid, time: Instant)

    @Query(
        "UPDATE Playlists SET isRemoteRemoved = :isRemoteRemoved WHERE id = :id AND isRemoteRemoved != :isRemoteRemoved"
    )
    suspend fun setRemoteRemoved(id: Uuid, isRemoteRemoved: Boolean)

    @Query("DELETE FROM Playlists WHERE id = :id AND isRemoteRemoved = 1")
    suspend fun deleteUnavailable(id: Uuid)

    @Query("DELETE FROM Playlists WHERE id = :id")
    suspend fun delete(id: Uuid)

    @Query("DELETE FROM PlaylistSongs WHERE playlistId = :playlistId")
    suspend fun deleteSongs(playlistId: Uuid)

    @Insert
    suspend fun insertSongs(songs: List<PlaylistSongCrossRef>)

    @Query(
        "SELECT COALESCE(MAX(position) + 1, 0) FROM PlaylistSongs WHERE playlistId = :playlistId"
    )
    suspend fun nextPosition(playlistId: Uuid): Int

    @Query(
        """
        INSERT OR IGNORE INTO PlaylistSongs(playlistId, songId, position)
        SELECT :playlistId, :songId, :position
        WHERE EXISTS (SELECT 1 FROM Songs WHERE id = :songId)
          AND EXISTS (SELECT 1 FROM Playlists WHERE id = :playlistId)
        """
    )
    suspend fun insertSongIfCached(playlistId: Uuid, songId: Uuid, position: Int): Long

    @Query("UPDATE Playlists SET updatedAt = NULL WHERE id = :id")
    suspend fun invalidateUpdatedAt(id: Uuid)

    @Query(
        "UPDATE Playlists SET lastActivityAt = :now WHERE id = :id AND lastActivityAt < :now"
    )
    suspend fun recordAppend(id: Uuid, now: Instant)

    @Transaction
    suspend fun appendSong(playlistId: Uuid, songId: Uuid, now: Instant) {
        invalidateUpdatedAt(playlistId)
        if (insertSongIfCached(playlistId, songId, nextPosition(playlistId)) != -1L) {
            recordAppend(playlistId, now)
        }
    }

    @Transaction
    suspend fun replaceSongs(playlistId: Uuid, songs: List<PlaylistSongCrossRef>) {
        deleteSongs(playlistId)
        insertSongs(songs)
    }
}
