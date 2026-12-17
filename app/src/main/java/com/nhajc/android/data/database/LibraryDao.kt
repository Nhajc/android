package com.nhajc.android.data.database

import androidx.paging.PagingSource
import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Transaction
import com.nhajc.android.data.database.model.ArtistEntity
import com.nhajc.android.data.database.model.PlaylistWithOwner
import com.nhajc.android.data.database.model.ReleaseWithArtists
import com.nhajc.android.data.database.model.SongWithArtists
import com.nhajc.android.data.model.ArtistSort
import com.nhajc.android.data.model.DownloadSort
import com.nhajc.android.data.model.LibrarySort
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow

data class LibraryRow(val id: Uuid, val updatedAt: Instant?, val membership: Instant?, val artworkUrl: String?)

private const val FAVORITES_QUERY = """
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

private const val DOWNLOADS_QUERY = """
    SELECT * FROM Songs
    WHERE fileQuality IS NOT NULL
      AND (:query IS NULL OR instr(searchTitle, :query) > 0)
    ORDER BY
      CASE WHEN :sort = 'RECENT' THEN downloadedAt END DESC,
      CASE WHEN :sort = 'ARTIST' THEN (SELECT a.searchName FROM SongArtists sa JOIN Artists a ON a.id = sa.artistId WHERE sa.songId = Songs.id AND sa.position = 0) END,
      searchTitle,
      id
    """

@Dao
interface LibraryDao {
    @Query(
        """
        SELECT coverUrl FROM Releases WHERE coverUrl IS NOT NULL AND downloadedAt IS NOT NULL
        UNION
        SELECT coverUrl FROM Playlists
        WHERE coverUrl IS NOT NULL AND downloadedAt IS NOT NULL AND NOT isRemoteRemoved
        UNION
        SELECT coverUrl FROM Songs WHERE coverUrl IS NOT NULL AND id IN (SELECT id FROM WantedSongs)
        """
    )
    fun observeOfflineArtwork(): Flow<List<String>>

    @Query(
        """
        SELECT id, updatedAt, savedAt AS membership, coverUrl AS artworkUrl
        FROM Releases
        WHERE savedAt IS NOT NULL
        ORDER BY id
        """
    )
    suspend fun releasesForSync(): List<LibraryRow>

    @Query(
        """
        SELECT id, updatedAt, savedAt AS membership, coverUrl AS artworkUrl
        FROM Playlists
        WHERE savedAt IS NOT NULL
        ORDER BY id
        """
    )
    suspend fun playlistsForSync(): List<LibraryRow>

    @Query(
        """
        SELECT id, updatedAt, followedAt AS membership, avatarUrl AS artworkUrl
        FROM Artists
        WHERE followedAt IS NOT NULL
        ORDER BY id
        """
    )
    suspend fun artistsForSync(): List<LibraryRow>

    @Query(
        """
        SELECT id, updatedAt, favoritedAt AS membership, coverUrl AS artworkUrl
        FROM Songs
        WHERE favoritedAt IS NOT NULL
        OR downloadChoice = 'ALWAYS'
        OR downloadedAt IS NOT NULL
        ORDER BY id
        """
    )
    suspend fun songsForSync(): List<LibraryRow>

    @Transaction
    @Query(
        "SELECT * FROM Releases WHERE savedAt IS NOT NULL ORDER BY lastActivityAt DESC, searchTitle, id LIMIT :limit"
    )
    fun homeReleases(limit: Int): Flow<List<ReleaseWithArtists>>

    @Transaction
    @Query(
        "SELECT * FROM Playlists WHERE savedAt IS NOT NULL ORDER BY lastActivityAt DESC, searchTitle, id LIMIT :limit"
    )
    fun homePlaylists(limit: Int): Flow<List<PlaylistWithOwner>>

    @Query(
        "SELECT * FROM Artists WHERE followedAt IS NOT NULL ORDER BY lastActivityAt DESC, searchName, id LIMIT :limit"
    )
    fun homeArtists(limit: Int): Flow<List<ArtistEntity>>

    @Transaction
    @Query(
        "SELECT * FROM Songs WHERE favoritedAt IS NOT NULL ORDER BY lastActivityAt DESC, searchTitle, id LIMIT :limit"
    )
    fun homeFavorites(limit: Int): Flow<List<SongWithArtists>>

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

    @Transaction
    @Query(
        """
        SELECT * FROM Playlists
        WHERE savedAt IS NOT NULL
          AND (:query IS NULL OR instr(searchTitle, :query) > 0)
          AND (:sort != 'DOWNLOADED' OR downloadedAt IS NOT NULL)
        ORDER BY
          CASE WHEN :sort = 'RECENT' THEN lastActivityAt END DESC,
          CASE WHEN :sort = 'DOWNLOADED' THEN downloadedAt END DESC,
          CASE WHEN :sort = 'ARTIST' THEN (SELECT username FROM Users WHERE Users.id = Playlists.ownerId) END COLLATE NOCASE,
          searchTitle,
          id
        """
    )
    fun playlists(query: String?, sort: LibrarySort): PagingSource<Int, PlaylistWithOwner>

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
    fun artists(query: String?, sort: ArtistSort): PagingSource<Int, ArtistEntity>

    @Transaction
    @Query(FAVORITES_QUERY)
    fun songs(query: String?, sort: LibrarySort): PagingSource<Int, SongWithArtists>

    @Transaction
    @Query(FAVORITES_QUERY)
    suspend fun songList(query: String?, sort: LibrarySort): List<SongWithArtists>

    @Transaction
    @Query(DOWNLOADS_QUERY)
    fun downloads(query: String?, sort: DownloadSort): PagingSource<Int, SongWithArtists>

    @Transaction
    @Query(DOWNLOADS_QUERY)
    suspend fun downloadList(query: String?, sort: DownloadSort): List<SongWithArtists>

    @Query("DELETE FROM Playlists WHERE savedAt IS NULL AND downloadedAt IS NULL")
    suspend fun deleteUnusedPlaylists()

    @Query(
        """
        DELETE FROM Songs
        WHERE favoritedAt IS NULL
          AND fileQuality IS NULL
          AND downloadChoice = 'INHERIT'
          AND id NOT IN (SELECT songId FROM PlaylistSongs)
          AND id NOT IN (SELECT songId FROM QueueItems)
          AND releaseId NOT IN (
              SELECT id FROM Releases WHERE savedAt IS NOT NULL OR downloadedAt IS NOT NULL
          )
        """
    )
    suspend fun deleteUnusedSongs()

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
        DELETE FROM Artists
        WHERE followedAt IS NULL
          AND id NOT IN (SELECT artistId FROM ReleaseArtists)
          AND id NOT IN (SELECT artistId FROM SongArtists)
        """
    )
    suspend fun deleteUnusedArtists()

    @Query("DELETE FROM Users WHERE id NOT IN (SELECT ownerId FROM Playlists)")
    suspend fun deleteUnusedUsers()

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

    @Query(
        """
        UPDATE Artists SET lastActivityAt = :time
        WHERE followedAt IS NOT NULL AND lastActivityAt < :time
          AND id IN (SELECT artistId FROM SongArtists WHERE songId = :id)
    """
    )
    suspend fun playCredits(id: Uuid, time: Instant)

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

    @Query(
        """
        UPDATE Playlists SET lastActivityAt = :time
        WHERE id = :id AND savedAt IS NOT NULL AND lastActivityAt < :time AND isRemoteRemoved = 0
    """
    )
    suspend fun playPlaylist(id: Uuid, time: Instant)

    @Transaction
    suspend fun deleteUnused() {
        deleteUnusedPlaylists()
        deleteUnusedSongs()
        deleteUnusedReleases()
        deleteUnusedArtists()
        deleteUnusedUsers()
    }
}
