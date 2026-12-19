package com.nhajc.android.data.database

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import com.nhajc.android.data.database.model.QueuedSongEntity
import com.nhajc.android.data.database.model.QueuedSongWithArtists
import kotlinx.coroutines.flow.Flow

@Dao
interface QueueDao {
    @Transaction
    @Query(
        """
        SELECT s.*, q.position, q.collectionType, q.collectionId
        FROM QueuedSongs q JOIN Songs s ON s.id = q.songId
        ORDER BY q.position
        """
    )
    fun observeSongs(): Flow<List<QueuedSongWithArtists>>

    @Query("DELETE FROM QueuedSongs")
    suspend fun deleteAll()

    @Insert
    suspend fun insert(items: List<QueuedSongEntity>)

    @Transaction
    suspend fun replace(items: List<QueuedSongEntity>) {
        deleteAll()
        insert(items)
    }
}
