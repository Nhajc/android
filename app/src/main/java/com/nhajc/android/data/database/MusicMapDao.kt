package com.nhajc.android.data.database

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.nhajc.android.data.database.model.MusicMapEventEntity
import kotlin.uuid.Uuid

@Dao
interface MusicMapDao {
    @Query("SELECT * FROM MusicMapOutbox WHERE ownerId = :ownerId ORDER BY createdAt, id LIMIT 50")
    suspend fun pending(ownerId: Uuid): List<MusicMapEventEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun enqueue(event: MusicMapEventEntity)

    @Query("DELETE FROM MusicMapOutbox WHERE id IN (:ids) AND ownerId = :ownerId")
    suspend fun acknowledge(ownerId: Uuid, ids: List<Uuid>)

    @Query("DELETE FROM MusicMapOutbox WHERE ownerId = :ownerId")
    suspend fun clearEvents(ownerId: Uuid)

    @Query("DELETE FROM MusicMapOutbox WHERE ownerId = :ownerId AND epoch != :epoch")
    suspend fun clearStaleEvents(ownerId: Uuid, epoch: Uuid)
}
