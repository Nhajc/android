package com.nhajc.android.data.database

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

@Entity(tableName = "MusicMapCache", primaryKeys = ["owner", "cacheKey"])
data class MusicMapCache(val owner: String, val cacheKey: String, val payload: String)

@Entity(tableName = "MusicMapPreferences", primaryKeys = ["owner"])
data class MusicMapPreferenceRow(val owner: String, val payload: String)

@Entity(tableName = "MusicMapOutbox", primaryKeys = ["id"])
data class MusicMapEventRow(val id: String, val owner: String, val payload: String, val createdAt: Long)

@Entity(tableName = "MusicMapProgress", primaryKeys = ["owner"])
data class MusicMapProgressRow(val owner: String, val payload: String)

@Serializable
data class MusicPlaybackState(
    val owner: String,
    val songId: String,
    val eventId: String,
    val startedAt: String,
    val elapsedMs: Long = 0,
    val epoch: String? = null,
    val confirmationId: String? = null,
    val emitted: Boolean = false
)

@Dao
interface MusicMapDao {
    @Query("SELECT * FROM MusicMapCache WHERE owner=:owner AND cacheKey=:key")
    suspend fun cache(owner: String, key: String): MusicMapCache?

    @Upsert suspend fun cache(row: MusicMapCache)

    @Query("DELETE FROM MusicMapCache WHERE owner=:owner")
    suspend fun clearCache(owner: String)

    @Query("SELECT * FROM MusicMapPreferences WHERE owner=:owner")
    fun observePreferences(owner: String): Flow<MusicMapPreferenceRow?>

    @Query("SELECT * FROM MusicMapPreferences WHERE owner=:owner")
    suspend fun preferences(owner: String): MusicMapPreferenceRow?

    @Upsert suspend fun preferences(row: MusicMapPreferenceRow)

    @Query("DELETE FROM MusicMapPreferences WHERE owner=:owner")
    suspend fun clearPreferences(owner: String)

    @Query("SELECT * FROM MusicMapOutbox WHERE owner=:owner ORDER BY createdAt,id LIMIT 50")
    suspend fun pending(owner: String): List<MusicMapEventRow>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun enqueue(row: MusicMapEventRow)

    @Query("DELETE FROM MusicMapOutbox WHERE id IN (:ids) AND owner=:owner")
    suspend fun acknowledge(owner: String, ids: List<String>)

    @Query("DELETE FROM MusicMapOutbox WHERE owner=:owner")
    suspend fun clearEvents(owner: String)

    @Query("SELECT * FROM MusicMapProgress WHERE owner=:owner")
    suspend fun progress(owner: String): MusicMapProgressRow?

    @Upsert suspend fun progress(row: MusicMapProgressRow)

    @Query("DELETE FROM MusicMapProgress WHERE owner=:owner")
    suspend fun clearProgress(owner: String)
}
