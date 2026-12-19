package com.nhajc.android.data.database

import androidx.paging.PagingSource
import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import com.nhajc.android.data.database.model.ReleaseArtistCrossRef
import com.nhajc.android.data.database.model.ReleaseEntity
import com.nhajc.android.data.database.model.ReleaseInfo
import com.nhajc.android.data.database.model.ReleaseWithArtists
import com.nhajc.android.data.database.model.SongWithArtists
import com.nhajc.android.data.database.model.SyncRow
import com.nhajc.android.data.model.LibrarySort
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow

@Dao
interface ReleaseDao {
    @Query("SELECT * FROM Releases WHERE id IN (:ids)")
    suspend fun existing(ids: List<Uuid>): List<ReleaseEntity>

    @Transaction
    @Query(
        """
        SELECT r.* FROM Releases r JOIN ReleaseArtists ra ON ra.releaseId = r.id
        WHERE ra.artistId = :artistId ORDER BY r.releaseDate DESC, r.id
        """
    )
    fun observeDiscography(artistId: Uuid): Flow<List<ReleaseWithArtists>>

    @Query("DELETE FROM ReleaseArtists WHERE artistId = :artistId AND releaseId NOT IN (:ids)")
    suspend fun removeStaleDiscographyCredits(artistId: Uuid, ids: List<Uuid>)

    @Query("DELETE FROM Releases WHERE id = :id")
    suspend fun delete(id: Uuid)

    @Transaction
    @Query("SELECT * FROM Releases WHERE id = :id")
    fun observe(id: Uuid): Flow<ReleaseWithArtists?>

    @Transaction
    @Query("SELECT * FROM Songs WHERE releaseId = :id ORDER BY trackNumber, id")
    fun observeSongs(id: Uuid): Flow<List<SongWithArtists>>

    @Upsert(entity = ReleaseEntity::class)
    suspend fun upsertFromServer(releases: List<ReleaseInfo>)

    @Query("UPDATE Releases SET savedAt = NULL, lastActivityAt = NULL, downloadedAt = NULL WHERE id = :id")
    suspend fun clearMembership(id: Uuid)

    @Query(
        """
        UPDATE Releases
        SET savedAt = :time, lastActivityAt = :time, updatedAt = NULL
        WHERE id = :id
        AND savedAt IS NULL
        """
    )
    suspend fun markSaved(id: Uuid, time: Instant)

    @Query("UPDATE Releases SET downloadedAt = :downloadedAt WHERE id = :id")
    suspend fun setDownloadedAt(id: Uuid, downloadedAt: Instant?)

    @Query("UPDATE Releases SET downloadedAt = :time WHERE id = :id AND downloadedAt IS NULL")
    suspend fun selectDownload(id: Uuid, time: Instant)

    @Query("DELETE FROM ReleaseArtists WHERE releaseId = :releaseId")
    suspend fun deleteArtists(releaseId: Uuid)

    @Insert
    suspend fun insertArtists(artists: List<ReleaseArtistCrossRef>)

    @Transaction
    suspend fun replaceArtists(releaseId: Uuid, artists: List<ReleaseArtistCrossRef>) {
        deleteArtists(releaseId)
        insertArtists(artists)
    }

    @Query(
        "SELECT DISTINCT coverUrl FROM Releases WHERE coverUrl IS NOT NULL AND downloadedAt IS NOT NULL"
    )
    fun observeOfflineCoverUrls(): Flow<List<String>>

    @Query(
        """
        SELECT id, updatedAt, savedAt, coverUrl AS artworkUrl
        FROM Releases
        WHERE savedAt IS NOT NULL
        ORDER BY id
        """
    )
    suspend fun releasesForSync(): List<SyncRow>

    @Transaction
    @Query(
        "SELECT * FROM Releases WHERE savedAt IS NOT NULL ORDER BY lastActivityAt DESC, searchTitle, id LIMIT :limit"
    )
    fun homeReleases(limit: Int): Flow<List<ReleaseWithArtists>>

    @Transaction
    @Query(
        """
        SELECT * FROM Releases
        WHERE savedAt IS NOT NULL
          AND (:query IS NULL OR instr(searchTitle, :query) > 0)
          AND (:sort != 'DOWNLOADED' OR downloadedAt IS NOT NULL)
        ORDER BY
          CASE WHEN :sort = 'RECENT' THEN lastActivityAt END DESC,
          CASE WHEN :sort = 'DOWNLOADED' THEN downloadedAt END DESC,
          CASE WHEN :sort = 'ARTIST' THEN (SELECT a.searchName FROM ReleaseArtists ra JOIN Artists a ON a.id = ra.artistId WHERE ra.releaseId = Releases.id AND ra.position = 0) END,
          searchTitle,
          id
        """
    )
    fun releases(query: String?, sort: LibrarySort): PagingSource<Int, ReleaseWithArtists>

    @Query(
        """
        DELETE FROM Releases
        WHERE savedAt IS NULL
          AND downloadedAt IS NULL
          AND id NOT IN (SELECT releaseId FROM Songs)
          AND id NOT IN (
              SELECT ra.releaseId FROM ReleaseArtists ra JOIN Artists a ON a.id = ra.artistId
              WHERE a.followedAt IS NOT NULL
          )
        """
    )
    suspend fun deleteUnusedReleases()

    @Query(
        """
        UPDATE Releases
        SET lastActivityAt = :time
        WHERE id = :id
        AND savedAt IS NOT NULL
        AND lastActivityAt < :time
        """
    )
    suspend fun playRelease(id: Uuid, time: Instant)
}
