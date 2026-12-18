package com.nhajc.android.data.repository

import android.content.Context
import androidx.room3.withWriteTransaction
import com.nhajc.android.data.database.AppDatabase
import com.nhajc.android.data.database.model.ArtistEntity
import com.nhajc.android.data.database.model.PlaylistInfo
import com.nhajc.android.data.database.model.PlaylistSongCrossRef
import com.nhajc.android.data.database.model.SongArtistCrossRef
import com.nhajc.android.data.database.model.asModel
import com.nhajc.android.data.datastore.SessionDataStore
import com.nhajc.android.data.model.AppError
import com.nhajc.android.data.model.AppException
import com.nhajc.android.data.model.ArtistSummary
import com.nhajc.android.data.model.Playlist
import com.nhajc.android.data.model.PlaylistEdit
import com.nhajc.android.data.model.Song
import com.nhajc.android.data.network.LibraryApi
import com.nhajc.android.data.network.PlaylistApi
import com.nhajc.android.data.network.model.PlaylistRequest
import com.nhajc.android.data.network.model.PlaylistResponse
import com.nhajc.android.data.network.model.PlaylistSummaryResponse
import com.nhajc.android.data.network.model.ProblemDetail
import com.nhajc.android.data.network.networkJson
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException

@Singleton
class PlaylistRepository @Inject constructor(
    private val playlistApi: PlaylistApi,
    private val libraryApi: LibraryApi,
    private val libraryRepository: LibraryRepository,
    private val database: AppDatabase,
    private val session: SessionDataStore,
    @ApplicationContext private val context: Context,
    private val artwork: OfflineArtwork
) {
    private val userDao = database.userDao()
    private val artistDao = database.artistDao()
    private val playlistDao = database.playlistDao()
    private val songDao = database.songDao()

    fun playlist(id: Uuid): Flow<Playlist?> = playlistDao.observe(id).map { it?.asModel() }

    fun songs(id: Uuid): Flow<List<Song>> = playlistDao.observeSongs(id).map { songs -> songs.map { it.asModel() } }

    fun ownedPlaylists(ownerId: Uuid): Flow<List<Playlist>> =
        playlistDao.observeOwned(ownerId).map { playlists -> playlists.map { it.asModel() } }

    suspend fun refresh(id: Uuid) = session.withAccount {
        val playlist = call { playlistApi.getPlaylist(id) }

        store(playlist)
    }

    suspend fun create(title: String, firstSong: Song? = null): Uuid = session.withAccount {
        val songIds = listOfNotNull(firstSong?.id)
        val request = PlaylistRequest(title = title, isPrivate = false, songIds = songIds)
        val playlist = call(conflict = AppError.PLAYLIST_LIMIT) {
            playlistApi.createPlaylist(request, null)
        }

        database.withWriteTransaction {
            if (firstSong != null) database.cacheSongsIfMissing(listOf(firstSong))
            store(playlist, songIds)
        }

        playlist.id
    }

    suspend fun addSong(playlistId: Uuid, song: Song) = session.withAccount {
        call(conflict = AppError.PLAYLIST_FULL) { playlistApi.addSong(playlistId, song.id) }

        database.withWriteTransaction {
            database.cacheSongsIfMissing(listOf(song))
            playlistDao.appendSong(playlistId, song.id, Clock.System.now())
        }
    }

    suspend fun setSaved(id: Uuid, isSaved: Boolean) = session.withAccount {
        if (isSaved) {
            call { libraryApi.savePlaylist(id) }
            playlistDao.markSaved(id, Clock.System.now())
        } else {
            call { libraryApi.removePlaylist(id) }
            database.withWriteTransaction {
                playlistDao.clearMembership(id)
                playlistDao.setDownloadedAt(id, null)
            }
        }
    }

    suspend fun beginEdit(id: Uuid): PlaylistEdit = session.withAccount {
        val response = call { playlistApi.getPlaylist(id) }
        store(response)
        PlaylistEdit(
            response.title,
            response.isPrivate,
            response.coverUrl,
            response.songs.map { song ->
                Song(
                    song.id, song.title, song.trackNumber, song.durationSeconds,
                    song.artists.map { ArtistSummary(it.id, it.name, it.avatarUrl) }, song.releaseId, song.releaseTitle,
                    song.coverUrl, song.lastActivityAt, song.favoritedAt
                )
            },
            response.updatedAt
        )
    }

    suspend fun updateFull(id: Uuid, draft: PlaylistEdit) = session.withAccount {
        val title = draft.title.trim()
        if (title.length !in 1..255 || draft.songs.size > 1000 ||
            draft.songs.map { it.id }.distinct().size != draft.songs.size
        ) {
            throw AppException(AppError.INVALID_INPUT)
        }
        val file = try {
            draft.image?.let { readCover(it) }
        } catch (
            exception: IOException
        ) {
            throw AppException(AppError.INVALID_AVATAR, exception)
        } catch (
            exception: SecurityException
        ) {
            throw AppException(AppError.INVALID_AVATAR, exception)
        }
        val summary = call(conflict = AppError.CONFLICT) {
            playlistApi.updatePlaylist(
                id,
                PlaylistRequest(title, draft.isPrivate, draft.songs.map { it.id }, draft.updatedAt),
                file
            )
        }
        store(summary, draft.songs.map { it.id })
    }

    suspend fun saveCopy(id: Uuid): Uuid = session.withAccount { accountId ->
        val original = playlist(id).first() ?: throw AppException(AppError.NOT_FOUND)
        val request = PlaylistRequest(original.title.take(245) + " (copy)", true, songs(id).first().map { it.id })
        val cover = artwork.cachedCover(accountId, original.coverUrl)
        val file = cover?.asPart()
        val (response, songIds) = call(conflict = AppError.PLAYLIST_LIMIT) {
            createPlaylistCopy(request, libraryRepository::removeUnavailableSongs) {
                playlistApi.createPlaylist(it, file)
            }
        }
        val copiedCoverUrl = response.coverUrl
        if (cover != null && copiedCoverUrl != null) artwork.storeCopy(accountId, copiedCoverUrl, cover)

        database.withWriteTransaction {
            val downloadedAt = playlistDao.downloadedAt(id)
            store(response, songIds)
            playlistDao.setDownloadedAt(response.id, downloadedAt)
            playlistDao.deleteUnavailable(id)
        }
        response.id
    }

    private suspend fun readCover(uri: android.net.Uri): okhttp3.MultipartBody.Part =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > 5 * 1024 * 1024) throw AppException(AppError.INVALID_AVATAR)
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
                ?: throw AppException(AppError.INVALID_AVATAR)
            if (bytes.size > 5 * 1024 * 1024 || bytes.isEmpty()) throw AppException(AppError.INVALID_AVATAR)
            val mime = context.contentResolver.getType(uri)?.takeIf { it == "image/png" || it == "image/jpeg" }
                ?: throw AppException(AppError.INVALID_AVATAR)
            okhttp3.MultipartBody.Part.createFormData("file", "cover", bytes.toRequestBody(mime.toMediaType()))
        }

    suspend fun removeUnavailable(id: Uuid) = session.withAccount {
        playlistDao.deleteUnavailable(id)
    }

    suspend fun delete(id: Uuid) = session.withAccount {
        call { libraryApi.removePlaylist(id) }

        playlistDao.delete(id)
    }

    private suspend fun store(playlist: PlaylistSummaryResponse, songIds: List<Uuid>) {
        database.withWriteTransaction {
            userDao.upsert(listOf(playlist.owner.asEntity()))
            database.storePlaylists(listOf(playlist.asInfo()))
            playlistDao.setRemoteRemoved(playlist.id, false)
            playlistDao.replaceSongs(
                playlist.id,
                songIds.mapIndexed { position, songId -> PlaylistSongCrossRef(playlist.id, songId, position) }
            )
        }
    }

    private suspend fun store(playlist: PlaylistResponse) {
        val artists = mutableMapOf<Uuid, ArtistEntity>()

        for (song in playlist.songs) {
            for (artist in song.artists) {
                artists.putIfAbsent(artist.id, artist.asEntity())
            }
        }

        val positions = playlist.songs.mapIndexed { position, song ->
            PlaylistSongCrossRef(playlist.id, song.id, position)
        }

        database.withWriteTransaction {
            userDao.upsert(listOf(playlist.owner.asEntity()))
            database.storeArtists(artists.values.toList())
            database.storeSongs(playlist.songs.map { it.asInfo() })

            for (song in playlist.songs) {
                val credits = song.artists.mapIndexed { position, artist ->
                    SongArtistCrossRef(song.id, artist.id, position)
                }

                songDao.replaceArtists(song.id, credits)
            }

            database.storePlaylists(listOf(playlist.asInfo()))
            playlistDao.setRemoteRemoved(playlist.id, false)
            playlistDao.replaceSongs(playlist.id, positions)
        }
    }

    private suspend fun <T> call(conflict: AppError = AppError.SERVER, block: suspend () -> T): T {
        try {
            return block()
        } catch (exception: HttpException) {
            val error = when (exception.code()) {
                400 -> AppError.INVALID_INPUT
                401 -> AppError.SESSION_ENDED
                403 -> AppError.FORBIDDEN
                404 -> AppError.NOT_FOUND
                409 -> conflict
                else -> AppError.SERVER
            }

            throw AppException(error, exception)
        } catch (exception: IOException) {
            throw AppException(AppError.NETWORK, exception)
        }
    }
}

internal suspend fun createPlaylistCopy(
    request: PlaylistRequest,
    removeUnavailableSongs: suspend (Set<Uuid>) -> Unit,
    create: suspend (PlaylistRequest) -> PlaylistSummaryResponse
): Pair<PlaylistSummaryResponse, List<Uuid>> {
    suspend fun removeMissingSongs(exception: HttpException, songIds: List<Uuid>): List<Uuid> {
        val missing = exception.missingSongIds()
        if (missing.isEmpty() || !songIds.toSet().containsAll(missing)) throw exception
        removeUnavailableSongs(missing)
        val remaining = songIds.filterNot { it in missing }
        if (remaining.isEmpty()) throw AppException(AppError.PLAYLIST_SONGS_UNAVAILABLE, exception)
        return remaining
    }

    val remaining = try {
        return create(request) to request.songIds
    } catch (exception: HttpException) {
        removeMissingSongs(exception, request.songIds)
    }

    val retry = request.copy(songIds = remaining)
    try {
        return create(retry) to remaining
    } catch (exception: HttpException) {
        removeMissingSongs(exception, remaining)
        throw exception
    }
}

private fun HttpException.missingSongIds(): Set<Uuid> {
    if (code() != 404) return emptySet()
    return try {
        val body = response()?.errorBody()?.use { it.string() } ?: return emptySet()
        networkJson.decodeFromString<ProblemDetail>(body).songIds.toSet()
    } catch (_: IllegalArgumentException) {
        emptySet()
    } catch (_: IOException) {
        emptySet()
    }
}

internal fun PlaylistSummaryResponse.asInfo() = PlaylistInfo(
    id,
    title,
    searchText(title),
    owner.id,
    isPrivate,
    coverUrl,
    lastActivityAt,
    updatedAt,
    savedAt
)

internal fun PlaylistResponse.asInfo() = PlaylistInfo(
    id = id,
    title = title,
    searchTitle = searchText(title),
    ownerId = owner.id,
    isPrivate = isPrivate,
    coverUrl = coverUrl,
    lastActivityAt = lastActivityAt,
    updatedAt = updatedAt,
    savedAt = savedAt
)
