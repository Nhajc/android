package com.nhajc.android.data.database

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Upsert
import com.nhajc.android.data.database.model.ArtistEntity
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

    @Query("UPDATE Artists SET followedAt = NULL, lastActivityAt = NULL")
    suspend fun clearLastActivityAt()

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
}
