package com.nhajc.android.data.database

import androidx.paging.PagingSource
import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Upsert
import com.nhajc.android.data.database.model.ArtistEntity
import com.nhajc.android.data.database.model.SyncRow
import com.nhajc.android.data.model.LibrarySort
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow

@Dao
interface ArtistDao {
    @Query("SELECT * FROM Artists WHERE id IN (:ids)")
    suspend fun existing(ids: List<Uuid>): List<ArtistEntity>

    @Query("SELECT * FROM Artists WHERE id = :id")
    fun observe(id: Uuid): Flow<ArtistEntity?>

    @Query("DELETE FROM Artists WHERE id = :id")
    suspend fun delete(id: Uuid)

    @Upsert
    suspend fun upsert(artists: List<ArtistEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(artists: List<ArtistEntity>)

    @Query("UPDATE Artists SET followedAt = NULL, lastActivityAt = NULL WHERE id = :id")
    suspend fun clearMembership(id: Uuid)

    @Query(
        """
        UPDATE Artists
        SET followedAt = :time, lastActivityAt = :time, updatedAt = NULL
        WHERE id = :id
        AND followedAt IS NULL
        """
    )
    suspend fun markSaved(id: Uuid, time: Instant)

    @Query(
        """
        SELECT id, updatedAt, followedAt AS savedAt, avatarUrl AS artworkUrl
        FROM Artists
        WHERE followedAt IS NOT NULL
        ORDER BY id
        """
    )
    suspend fun artistsForSync(): List<SyncRow>

    @Query(
        "SELECT * FROM Artists WHERE followedAt IS NOT NULL ORDER BY lastActivityAt DESC, searchName, id LIMIT :limit"
    )
    fun homeArtists(limit: Int): Flow<List<ArtistEntity>>

    @Query(
        """
        SELECT * FROM Artists
        WHERE followedAt IS NOT NULL
          AND (:query IS NULL OR instr(searchName, :query) > 0)
        ORDER BY
          CASE WHEN :sort = 'RECENT' THEN lastActivityAt END DESC,
          searchName,
          id
        """
    )
    fun artists(query: String?, sort: LibrarySort): PagingSource<Int, ArtistEntity>

    @Query(
        """
        DELETE FROM Artists
        WHERE followedAt IS NULL
          AND id NOT IN (SELECT artistId FROM ReleaseArtists)
          AND id NOT IN (SELECT artistId FROM SongArtists)
        """
    )
    suspend fun deleteUnusedArtists()

    @Query(
        """
        UPDATE Artists SET lastActivityAt = :time
        WHERE followedAt IS NOT NULL AND lastActivityAt < :time
          AND id IN (SELECT artistId FROM SongArtists WHERE songId = :id)
    """
    )
    suspend fun playCredits(id: Uuid, time: Instant)
}
