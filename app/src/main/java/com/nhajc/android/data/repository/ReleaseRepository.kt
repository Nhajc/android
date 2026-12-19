package com.nhajc.android.data.repository

import androidx.room3.withWriteTransaction
import com.nhajc.android.data.database.AppDatabase
import com.nhajc.android.data.database.model.ArtistEntity
import com.nhajc.android.data.database.model.ReleaseArtistCrossRef
import com.nhajc.android.data.database.model.ReleaseInfo
import com.nhajc.android.data.database.model.SongArtistCrossRef
import com.nhajc.android.data.database.model.SongInfo
import com.nhajc.android.data.database.model.asModel
import com.nhajc.android.data.model.Release
import com.nhajc.android.data.model.ReleaseError
import com.nhajc.android.data.model.ReleaseException
import com.nhajc.android.data.model.Song
import com.nhajc.android.data.network.CatalogApi
import com.nhajc.android.data.network.LibraryApi
import com.nhajc.android.data.network.model.ReleaseResponse
import com.nhajc.android.data.network.model.SongSummaryResponse
import com.nhajc.android.data.network.networkCall
import com.nhajc.android.playback.PlaybackController
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@Singleton
class ReleaseRepository @Inject constructor(
    private val catalog: CatalogApi,
    private val libraryApi: LibraryApi,
    private val session: AccountSession,
    private val database: AppDatabase,
    private val downloads: DownloadRepository,
    private val playback: Provider<PlaybackController>
) {
    private val releaseDao = database.releaseDao()
    private val songDao = database.songDao()

    fun release(id: Uuid): Flow<Release?> = releaseDao.observe(id).map { it?.asModel() }

    fun songs(id: Uuid): Flow<List<Song>> = releaseDao.observeSongs(id).map { songs -> songs.map { it.asModel() } }

    suspend fun refresh(id: Uuid) = session.withAccount(::sessionEnded) {
        val release = call { catalog.getRelease(id) }

        val artists = mutableMapOf<Uuid, ArtistEntity>()

        for (artist in release.artists) {
            artists.putIfAbsent(artist.id, artist.asEntity())
        }

        for (song in release.songs) {
            for (artist in song.artists) {
                artists.putIfAbsent(artist.id, artist.asEntity())
            }
        }

        val removed = database.withWriteTransaction {
            database.storeArtists(artists.values.toList())
            database.storeReleases(emptyList(), listOf(release.asInfo()))
            database.storeSongs(release.songs.map { it.asInfo(release) })

            val releaseCredits = release.artists.mapIndexed { position, artist ->
                ReleaseArtistCrossRef(release.id, artist.id, position)
            }

            releaseDao.replaceArtists(release.id, releaseCredits)

            for (song in release.songs) {
                val songCredits = song.artists.mapIndexed { position, artist ->
                    SongArtistCrossRef(song.id, artist.id, position)
                }

                songDao.replaceArtists(song.id, songCredits)
            }

            val ids = release.songs.mapTo(HashSet()) { it.id }
            val stale = songDao.songIdsForRelease(id).filterNot { it in ids }.toSet()
            stale.chunked(500).forEach { songDao.deleteByIds(it) }
            stale
        }
        if (removed.isNotEmpty()) {
            downloads.removeSongs(removed)
            withContext(Dispatchers.Main.immediate) {
                playback.get().removeSongs(removed)
            }
        }
    }

    suspend fun setSaved(id: Uuid, isSaved: Boolean) = session.withAccount(::sessionEnded) {
        if (isSaved) {
            call { libraryApi.saveRelease(id) }
            releaseDao.markSaved(id, Clock.System.now())
        } else {
            call { libraryApi.unsaveRelease(id) }
            releaseDao.clearMembership(id)
        }
    }

    private fun sessionEnded() = ReleaseException(ReleaseError.SESSION_ENDED)

    private suspend fun <T> call(block: suspend () -> T): T = networkCall(
        httpError = { error ->
            ReleaseException(
                when (error.code()) {
                    401 -> ReleaseError.SESSION_ENDED
                    404 -> ReleaseError.NOT_FOUND
                    else -> ReleaseError.SERVER
                },
                error
            )
        },
        networkError = { ReleaseException(ReleaseError.NETWORK, it) },
        serializationError = { ReleaseException(ReleaseError.INVALID_RESPONSE, it) },
        block = block
    )
}

fun ReleaseResponse.asInfo() = ReleaseInfo(
    id = id,
    title = title,
    searchTitle = searchText(title),
    releaseType = releaseType,
    releaseDate = releaseDate,
    coverUrl = coverUrl,
    lastActivityAt = lastActivityAt,
    updatedAt = updatedAt,
    savedAt = savedAt,
    songCount = songCount
)

fun SongSummaryResponse.asInfo(release: ReleaseResponse) = SongInfo(
    id = id,
    releaseId = release.id,
    releaseTitle = release.title,
    coverUrl = release.coverUrl,
    title = title,
    searchTitle = searchText(title),
    trackNumber = trackNumber,
    durationSeconds = durationSeconds,
    lastActivityAt = lastActivityAt,
    updatedAt = updatedAt,
    favoritedAt = favoritedAt
)
