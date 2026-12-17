package com.nhajc.android.data.repository

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.map
import androidx.room3.withWriteTransaction
import com.nhajc.android.data.database.AppDatabase
import com.nhajc.android.data.database.model.ArtistEntity
import com.nhajc.android.data.database.model.SongInfo
import com.nhajc.android.data.database.model.UserEntity
import com.nhajc.android.data.database.model.asModel
import com.nhajc.android.data.datastore.SessionDataStore
import com.nhajc.android.data.model.AppError
import com.nhajc.android.data.model.AppException
import com.nhajc.android.data.model.ArtistSort
import com.nhajc.android.data.model.ArtistSummary
import com.nhajc.android.data.model.DownloadSort
import com.nhajc.android.data.model.LibrarySort
import com.nhajc.android.data.model.Playlist
import com.nhajc.android.data.model.Release
import com.nhajc.android.data.model.Song
import com.nhajc.android.data.network.LibraryApi
import com.nhajc.android.data.network.model.ArtistSummaryResponse
import com.nhajc.android.data.network.model.SongResponse
import com.nhajc.android.data.network.model.UserSummaryResponse
import com.nhajc.android.playback.PlaybackController
import java.io.IOException
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import org.apache.commons.lang3.StringUtils
import retrofit2.HttpException

private const val PAGE_SIZE = 50
private const val MIN_QUERY_LENGTH = 3

@Singleton
class LibraryRepository @Inject constructor(
    private val libraryApi: LibraryApi,
    private val database: AppDatabase,
    private val session: SessionDataStore,
    private val downloads: DownloadRepository,
    private val playback: Provider<PlaybackController>
) {
    private val syncMutex = Mutex()

    @Volatile private var syncVersion = 0L
    private var syncedUser: Uuid? = null
    private val libraryDao = database.libraryDao()
    private val songDao = database.songDao()

    fun releases(query: String, sort: LibrarySort): Flow<PagingData<Release>> =
        pager { libraryDao.releases(searchKey(query), sort) }
            .map { page -> page.map { it.asModel() } }

    fun playlists(query: String, sort: LibrarySort): Flow<PagingData<Playlist>> =
        pager { libraryDao.playlists(searchKey(query), sort) }
            .map { page -> page.map { it.asModel() } }

    fun artists(query: String, sort: ArtistSort): Flow<PagingData<ArtistSummary>> =
        pager { libraryDao.artists(searchKey(query), sort) }
            .map { page -> page.map { it.asModel() } }

    fun songs(query: String, sort: LibrarySort): Flow<PagingData<Song>> =
        pager { libraryDao.songs(searchKey(query), sort) }
            .map { page -> page.map { it.asModel() } }

    fun downloads(query: String, sort: DownloadSort): Flow<PagingData<Song>> =
        pager { libraryDao.downloads(searchKey(query), sort) }
            .map { page -> page.map { it.asModel() } }

    suspend fun favoriteList(query: String, sort: LibrarySort): List<Song> =
        libraryDao.songList(searchKey(query), sort).map { it.asModel() }

    suspend fun downloadList(query: String, sort: DownloadSort): List<Song> =
        libraryDao.downloadList(searchKey(query), sort).map { it.asModel() }

    fun song(id: Uuid): Flow<Song?> = songDao.observe(id).map { it?.asModel() }

    suspend fun setFavorite(song: Song, isFavorite: Boolean) = session.withAccount {
        if (isFavorite) {
            call { libraryApi.favoriteSong(song.id) }
            database.withWriteTransaction {
                database.cacheSongsIfMissing(listOf(song.copy(favoritedAt = null)))
                songDao.markSaved(song.id, Clock.System.now())
            }
        } else {
            call { libraryApi.unfavoriteSong(song.id) }
            songDao.clearMembership(song.id)
        }
    }

    suspend fun sync() {
        val requestedVersion = syncVersion
        val actor = session.user.first()?.id ?: throw AppException(AppError.SESSION_ENDED)
        syncMutex.withLock {
            // Home, app startup and pull-to-refresh share an in-flight successful sync.
            if (syncVersion != requestedVersion && syncedUser == actor) return@withLock
            syncLibrary(actor)
            syncedUser = actor
            syncVersion++
        }
    }

    private suspend fun syncLibrary(actor: Uuid) {
        session.withAccount { current ->
            if (current != actor) throw AppException(AppError.SESSION_ENDED)
            val before = database.withWriteTransaction { database.librarySnapshot() }
            val response = call { libraryApi.sync(before.request()) }
            if (session.tokens.first() == null) throw AppException(AppError.SESSION_ENDED)
            val removed = database.withWriteTransaction { database.applySync(response) }
            removeSongMedia(removed)
        }
    }

    // Called while holding the account lock.
    internal suspend fun removeUnavailableSongs(ids: Set<Uuid>) = withContext(NonCancellable) {
        database.withWriteTransaction {
            for (id in ids) songDao.delete(id)
        }
        removeSongMedia(ids)
    }

    private suspend fun removeSongMedia(ids: Set<Uuid>) {
        if (ids.isEmpty()) return
        downloads.removeSongs(ids)
        withContext(Dispatchers.Main.immediate) { playback.get().removeSongs(ids) }
    }

    private fun <T : Any> pager(source: () -> PagingSource<Int, T>): Flow<PagingData<T>> =
        Pager(PagingConfig(pageSize = PAGE_SIZE), pagingSourceFactory = source).flow

    private suspend fun <T> call(block: suspend () -> T): T {
        try {
            return block()
        } catch (exception: HttpException) {
            val error = when (exception.code()) {
                400 -> AppError.INVALID_INPUT
                401 -> AppError.SESSION_ENDED
                else -> AppError.SERVER
            }

            throw AppException(error, exception)
        } catch (exception: SerializationException) {
            throw AppException(AppError.SERVER, exception)
        } catch (exception: IOException) {
            throw AppException(AppError.NETWORK, exception)
        }
    }
}

private fun searchKey(query: String): String? {
    val trimmed = query.trim()

    if (trimmed.length < MIN_QUERY_LENGTH) {
        return null
    }

    return searchText(trimmed)
}

internal fun searchText(text: String): String = StringUtils.stripAccents(text).lowercase()

internal fun UserSummaryResponse.asEntity() = UserEntity(id = id, username = username, avatarUrl = avatarUrl)

internal fun ArtistSummaryResponse.asEntity() = ArtistEntity(
    id = id,
    name = name,
    searchName = searchText(name),
    avatarUrl = avatarUrl,
    lastActivityAt = lastActivityAt,
    updatedAt = updatedAt,
    followedAt = followedAt
)

internal fun SongResponse.asInfo() = SongInfo(
    id = id,
    releaseId = releaseId,
    releaseTitle = releaseTitle,
    coverUrl = coverUrl,
    title = title,
    searchTitle = searchText(title),
    trackNumber = trackNumber,
    durationSeconds = durationSeconds,
    lastActivityAt = lastActivityAt,
    updatedAt = updatedAt,
    favoritedAt = favoritedAt
)
