package com.nhajc.android.data.database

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
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow

data class ReleaseTrack(val id: Uuid, val releaseId: Uuid)

@Dao
interface ReleaseDao {
    @Query("SELECT * FROM Releases WHERE id IN (:ids)")
    suspend fun existing(ids: List<Uuid>): List<ReleaseEntity>

    @Query(
        """
        SELECT r.* FROM Releases r JOIN ReleaseArtists ra ON ra.releaseId = r.id
        WHERE ra.artistId = :artistId ORDER BY r.releaseDate DESC, r.id
        """
    )
    fun observeDiscography(artistId: Uuid): Flow<List<ReleaseEntity>>

    @Query("DELETE FROM ReleaseArtists WHERE artistId = :artistId AND releaseId NOT IN (:ids)")
    suspend fun removeStaleDiscographyCredits(artistId: Uuid, ids: List<Uuid>)

    @Query(
        """
        SELECT s.id, s.releaseId FROM Songs s JOIN Releases r ON r.id = s.releaseId
        WHERE r.savedAt IS NOT NULL ORDER BY s.releaseId, s.trackNumber, s.id
        """
    )
    suspend fun savedTracks(): List<ReleaseTrack>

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

    @Query("UPDATE Releases SET savedAt = NULL, lastActivityAt = NULL")
    suspend fun clearLastActivityAt()

    @Query("UPDATE Releases SET savedAt = NULL, lastActivityAt = NULL WHERE id = :id")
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
}
