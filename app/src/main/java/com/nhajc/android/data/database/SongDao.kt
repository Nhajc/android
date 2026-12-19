package com.nhajc.android.data.database

import androidx.paging.PagingSource
import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.MapColumn
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import com.nhajc.android.data.database.model.DownloadChoice
import com.nhajc.android.data.database.model.SongArtistCrossRef
import com.nhajc.android.data.database.model.SongEntity
import com.nhajc.android.data.database.model.SongInfo
import com.nhajc.android.data.database.model.SongWithArtists
import com.nhajc.android.data.database.model.SyncRow
import com.nhajc.android.data.model.AudioQuality
import com.nhajc.android.data.model.DownloadSort
import com.nhajc.android.data.model.LibrarySort
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow

@Dao
interface SongDao {
    @Query("SELECT * FROM Songs WHERE id IN (:ids)")
    suspend fun existing(ids: List<Uuid>): List<SongEntity>

    @Query("SELECT id FROM Songs WHERE releaseId = :releaseId")
    suspend fun songIdsForRelease(releaseId: Uuid): List<Uuid>

    @Query("DELETE FROM Songs WHERE id = :id")
    suspend fun delete(id: Uuid)

    @Query("DELETE FROM Songs WHERE releaseId = :id")
    suspend fun deleteReleaseSongs(id: Uuid)

    @Upsert(entity = SongEntity::class)
    suspend fun upsertFromServer(songs: List<SongInfo>)

    @Insert(entity = SongEntity::class, onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(songs: List<SongInfo>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertArtistsIfMissing(artists: List<SongArtistCrossRef>)

    @Transaction
    @Query("SELECT * FROM Songs WHERE id = :id")
    fun observe(id: Uuid): Flow<SongWithArtists?>

    @Query("UPDATE Songs SET favoritedAt = NULL, lastActivityAt = NULL WHERE id = :id")
    suspend fun clearMembership(id: Uuid)

    @Query(
        """
        UPDATE Songs
        SET favoritedAt = :time, lastActivityAt = :time, updatedAt = NULL
        WHERE id = :id
        AND favoritedAt IS NULL
        """
    )
    suspend fun markSaved(id: Uuid, time: Instant)

    @Query("UPDATE Songs SET downloadChoice = :downloadChoice WHERE id = :id")
    suspend fun setDownloadChoice(id: Uuid, downloadChoice: DownloadChoice)

    @Query(
        """
        UPDATE Songs SET downloadChoice = :to
        WHERE releaseId = :releaseId AND downloadChoice = :from
        """
    )
    suspend fun replaceReleaseChoices(releaseId: Uuid, from: DownloadChoice, to: DownloadChoice)

    @Query(
        """
        UPDATE Songs SET downloadChoice = :to
        WHERE downloadChoice = :from
          AND id IN (SELECT songId FROM PlaylistSongs WHERE playlistId = :playlistId)
        """
    )
    suspend fun replacePlaylistChoices(playlistId: Uuid, from: DownloadChoice, to: DownloadChoice)

    @Query(
        """
        SELECT s.id FROM Songs s
        WHERE (:songId IS NULL OR s.id = :songId)
          AND (
            s.downloadChoice = 'ALWAYS' OR (
              s.downloadChoice = 'INHERIT' AND (
                EXISTS (SELECT 1 FROM Releases WHERE id = s.releaseId AND downloadedAt IS NOT NULL)
                OR EXISTS (
                  SELECT 1 FROM PlaylistSongs ps JOIN Playlists p ON p.id = ps.playlistId
                  WHERE ps.songId = s.id AND p.downloadedAt IS NOT NULL
                )
              )
            )
          )
        """
    )
    fun observeSelectedForDownload(songId: Uuid? = null): Flow<List<Uuid>>

    @Query("SELECT id, fileQuality FROM Songs WHERE downloadedAt IS NOT NULL AND fileQuality IS NOT NULL")
    fun observeDownloadedFiles(): Flow<
        Map<
            @MapColumn("id")
            Uuid,
            @MapColumn("fileQuality")
            AudioQuality
            >
        >

    @Query("SELECT DISTINCT coverUrl FROM Songs WHERE coverUrl IS NOT NULL AND downloadedAt IS NOT NULL")
    fun observeOfflineCoverUrls(): Flow<List<String>>

    @Query("SELECT fileQuality FROM Songs WHERE id = :id AND downloadedAt IS NOT NULL")
    suspend fun fileQuality(id: Uuid): AudioQuality?

    @Query("UPDATE Songs SET fileQuality = :quality, downloadedAt = :downloadedAt WHERE id = :id")
    suspend fun setFileDownloaded(id: Uuid, quality: AudioQuality, downloadedAt: Instant)

    @Query("UPDATE Songs SET fileQuality = NULL, downloadedAt = NULL WHERE id IN (:ids)")
    suspend fun clearFiles(ids: List<Uuid>)

    @Query("DELETE FROM Songs WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Uuid>)

    @Query("DELETE FROM SongArtists WHERE songId = :songId")
    suspend fun deleteArtists(songId: Uuid)

    @Insert
    suspend fun insertArtists(artists: List<SongArtistCrossRef>)

    @Transaction
    suspend fun replaceArtists(songId: Uuid, artists: List<SongArtistCrossRef>) {
        deleteArtists(songId)
        insertArtists(artists)
    }

    @Query(
        """
        SELECT id, updatedAt, favoritedAt AS savedAt, coverUrl AS artworkUrl
        FROM Songs
        WHERE favoritedAt IS NOT NULL
        OR downloadChoice = 'ALWAYS'
        OR downloadedAt IS NOT NULL
        ORDER BY id
        """
    )
    suspend fun songsForSync(): List<SyncRow>

    @Transaction
    @Query(
        "SELECT * FROM Songs WHERE favoritedAt IS NOT NULL ORDER BY lastActivityAt DESC, searchTitle, id LIMIT :limit"
    )
    fun homeFavorites(limit: Int): Flow<List<SongWithArtists>>

    @Transaction
    @Query(
        """
        SELECT * FROM Songs
        WHERE favoritedAt IS NOT NULL
          AND (:query IS NULL OR instr(searchTitle, :query) > 0)
          AND (:sort != 'DOWNLOADED' OR downloadedAt IS NOT NULL)
        ORDER BY
          CASE WHEN :sort = 'RECENT' THEN lastActivityAt END DESC,
          CASE WHEN :sort = 'DOWNLOADED' THEN downloadedAt END DESC,
          CASE WHEN :sort = 'ARTIST' THEN (SELECT a.searchName FROM SongArtists sa JOIN Artists a ON a.id = sa.artistId WHERE sa.songId = Songs.id AND sa.position = 0) END,
          searchTitle,
          id
        """
    )
    fun songs(query: String?, sort: LibrarySort): PagingSource<Int, SongWithArtists>

    @Transaction
    @Query(
        """
        SELECT * FROM Songs
        WHERE favoritedAt IS NOT NULL
          AND (:query IS NULL OR instr(searchTitle, :query) > 0)
          AND (:sort != 'DOWNLOADED' OR downloadedAt IS NOT NULL)
        ORDER BY
          CASE WHEN :sort = 'RECENT' THEN lastActivityAt END DESC,
          CASE WHEN :sort = 'DOWNLOADED' THEN downloadedAt END DESC,
          CASE WHEN :sort = 'ARTIST' THEN (SELECT a.searchName FROM SongArtists sa JOIN Artists a ON a.id = sa.artistId WHERE sa.songId = Songs.id AND sa.position = 0) END,
          searchTitle,
          id
        """
    )
    suspend fun songList(query: String?, sort: LibrarySort): List<SongWithArtists>

    @Transaction
    @Query(
        """
        SELECT * FROM Songs
        WHERE downloadedAt IS NOT NULL
          AND (:query IS NULL OR instr(searchTitle, :query) > 0)
        ORDER BY
          CASE WHEN :sort = 'RECENT' THEN downloadedAt END DESC,
          CASE WHEN :sort = 'ARTIST' THEN (SELECT a.searchName FROM SongArtists sa JOIN Artists a ON a.id = sa.artistId WHERE sa.songId = Songs.id AND sa.position = 0) END,
          searchTitle,
          id
        """
    )
    fun downloads(query: String?, sort: DownloadSort): PagingSource<Int, SongWithArtists>

    @Transaction
    @Query(
        """
        SELECT * FROM Songs
        WHERE downloadedAt IS NOT NULL
          AND (:query IS NULL OR instr(searchTitle, :query) > 0)
        ORDER BY
          CASE WHEN :sort = 'RECENT' THEN downloadedAt END DESC,
          CASE WHEN :sort = 'ARTIST' THEN (SELECT a.searchName FROM SongArtists sa JOIN Artists a ON a.id = sa.artistId WHERE sa.songId = Songs.id AND sa.position = 0) END,
          searchTitle,
          id
        """
    )
    suspend fun downloadList(query: String?, sort: DownloadSort): List<SongWithArtists>

    @Query(
        """
        DELETE FROM Songs
        WHERE favoritedAt IS NULL
          AND fileQuality IS NULL
          AND downloadChoice = 'INHERIT'
          AND id NOT IN (SELECT songId FROM PlaylistSongs)
          AND id NOT IN (SELECT songId FROM QueueSongs)
          AND releaseId NOT IN (
              SELECT id FROM Releases WHERE savedAt IS NOT NULL OR downloadedAt IS NOT NULL
          )
        """
    )
    suspend fun deleteUnusedSongs()

    @Query(
        """
        UPDATE Songs
        SET lastActivityAt = :time
        WHERE id = :id
        AND favoritedAt IS NOT NULL
        AND lastActivityAt < :time
        """
    )
    suspend fun playFavorite(id: Uuid, time: Instant)
}
