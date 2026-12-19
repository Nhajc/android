package com.nhajc.android.data.database

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query

@Entity(tableName = "MusicMapOutbox", primaryKeys = ["id"])
data class MusicMapEventRow(val id: String, val owner: String, val payload: String, val createdAt: Long)

@Dao
interface MusicMapDao {
    @Query("SELECT * FROM MusicMapOutbox WHERE owner=:owner ORDER BY createdAt,id LIMIT 50")
    suspend fun pending(owner: String): List<MusicMapEventRow>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun enqueue(row: MusicMapEventRow)

    @Query("DELETE FROM MusicMapOutbox WHERE id IN (:ids) AND owner=:owner")
    suspend fun acknowledge(owner: String, ids: List<String>)

    @Query("DELETE FROM MusicMapOutbox WHERE owner=:owner")
    suspend fun clearEvents(owner: String)
}
