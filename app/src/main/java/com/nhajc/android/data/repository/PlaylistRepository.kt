package com.nhajc.android.data.repository

import android.content.Context
import androidx.room3.withWriteTransaction
import com.nhajc.android.data.database.AppDatabase
import com.nhajc.android.data.database.model.ArtistEntity
import com.nhajc.android.data.database.model.PlaylistInfo
import com.nhajc.android.data.database.model.PlaylistSongCrossRef
import com.nhajc.android.data.database.model.SongArtistCrossRef
import com.nhajc.android.data.database.model.asModel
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
    private val database: AppDatabase,
    @ApplicationContext private val context: Context
) {
    private val userDao = database.userDao()
    private val artistDao = database.artistDao()
    private val playlistDao = database.playlistDao()
    private val songDao = database.songDao()

    fun playlist(id: Uuid): Flow<Playlist?> = playlistDao.observe(id).map { it?.asModel() }

    fun songs(id: Uuid): Flow<List<Song>> = playlistDao.observeSongs(id).map { songs -> songs.map { it.asModel() } }

    fun ownedPlaylists(ownerId: Uuid): Flow<List<Playlist>> =
        playlistDao.observeOwned(ownerId).map { playlists -> playlists.map { it.asModel() } }

    suspend fun refresh(id: Uuid) {
        val playlist = call { playlistApi.getPlaylist(id) }

        store(playlist)
    }

    suspend fun create(title: String): Uuid {
        val request = PlaylistRequest(title = title, isPrivate = false, songIds = emptyList())
        val playlist = call(conflict = AppError.PLAYLIST_LIMIT) {
            playlistApi.createPlaylist(request, null)
        }

        store(playlist)

        return playlist.id
    }

    suspend fun addSong(playlistId: Uuid, songId: Uuid) {
        call(conflict = AppError.PLAYLIST_FULL) { playlistApi.addSong(playlistId, songId) }

        playlistDao.appendSong(playlistId, songId)
    }

    suspend fun setSaved(id: Uuid, isSaved: Boolean) {
        if (isSaved) {
            call { libraryApi.savePlaylist(id) }
        } else {
            call { libraryApi.unsavePlaylist(id) }
        }

        val lastActivityAt = if (isSaved) {
            Clock.System.now()
        } else {
            null
        }

        database.withWriteTransaction {
            playlistDao.setLastActivityAt(id, lastActivityAt)

            if (!isSaved) {
                playlistDao.setDownloadedAt(id, null)
            }
        }
    }

    suspend fun beginEdit(id: Uuid): PlaylistEdit {
        val response = call { playlistApi.getPlaylist(id) }
        store(response)
        return PlaylistEdit(
            response.title,
            response.isPrivate,
            response.coverUrl,
            response.songs.map { song ->
                Song(
                    song.id, song.title, song.trackNumber, song.durationSeconds,
                    song.artists.map { ArtistSummary(it.id, it.name, it.avatarUrl) }, song.releaseId, song.releaseTitle,
                    song.coverUrl, song.favoritedAt != null
                )
            },
            response.revision
        )
    }

    suspend fun updateFull(id: Uuid, draft: PlaylistEdit) {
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
        call(conflict = AppError.CONFLICT) {
            playlistApi.updatePlaylist(
                id,
                PlaylistRequest(title, draft.isPrivate, draft.songs.map { it.id }, draft.revision),
                file
            )
        }
        // The write is confirmed. Update the cache before attempting an optional fresh GET.
        database.withWriteTransaction {
            playlistDao.updateDetails(
                id,
                title,
                searchText(title),
                draft.isPrivate,
                draft.image?.toString() ?: draft.coverUrl
            )
            playlistDao.replaceSongs(
                id,
                draft.songs.mapIndexed { position, song ->
                    PlaylistSongCrossRef(id, song.id, position)
                }
            )
        }
        try {
            refresh(id)
        } catch (exception: kotlinx.coroutines.CancellationException) {
            throw exception
        } catch (exception: Exception) {
            android.util.Log.w("PlaylistRepository", "Playlist saved; cache refresh will be retried", exception)
        }
    }

    suspend fun saveCopy(id: Uuid): Uuid {
        val original = playlist(id).first() ?: throw AppException(AppError.NOT_FOUND)
        val tracks = songs(id).first()
        val response =
            call(conflict = AppError.PLAYLIST_LIMIT) {
                playlistApi.createPlaylist(
                    PlaylistRequest(
                        original.title.take(245) + " (copy)",
                        true,
                        tracks.map {
                            it.id
                        }
                    ),
                    null
                )
            }
        store(response)
        return response.id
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

    suspend fun updateDetails(id: Uuid, title: String, isPrivate: Boolean) {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty() || trimmedTitle.length > 255) {
            throw AppException(AppError.INVALID_INPUT)
        }

        // PUT replaces the song list. Read the complete server list rather than
        // sending a potentially incomplete or stale local cache.
        val current = call { playlistApi.getPlaylist(id) }
        val request = PlaylistRequest(
            title = trimmedTitle,
            isPrivate = isPrivate,
            songIds = current.songs.map { it.id },
            revision = current.revision
        )
        call(conflict = AppError.CONFLICT) { playlistApi.updatePlaylist(id, request, null) }

        // The API returns 204; omitting the cover preserves the existing image.
        store(current.copy(title = trimmedTitle, isPrivate = isPrivate))
    }

    suspend fun delete(id: Uuid) {
        call { playlistApi.deletePlaylist(id) }

        playlistDao.delete(id)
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
            artistDao.upsert(artists.values.toList())
            songDao.upsertFromServer(playlist.songs.map { it.asInfo() })

            for (song in playlist.songs) {
                val credits = song.artists.mapIndexed { position, artist ->
                    SongArtistCrossRef(song.id, artist.id, position)
                }

                songDao.replaceArtists(song.id, credits)
            }

            playlistDao.upsertFromServer(listOf(playlist.asInfo()))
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

private fun PlaylistResponse.asInfo() = PlaylistInfo(
    id = id,
    title = title,
    searchTitle = searchText(title),
    ownerId = owner.id,
    isPrivate = isPrivate,
    coverUrl = coverUrl,
    lastActivityAt = lastActivityAt
)
