package com.nhajc.android.data.repository

import androidx.room3.withWriteTransaction
import com.nhajc.android.data.database.AppDatabase
import com.nhajc.android.data.datastore.SessionDataStore
import com.nhajc.android.data.model.Artist
import com.nhajc.android.data.model.ArtistError
import com.nhajc.android.data.model.ArtistException
import com.nhajc.android.data.model.ArtistRelease
import com.nhajc.android.data.network.ArtistApi
import com.nhajc.android.data.network.LibraryApi
import com.nhajc.android.data.network.model.ArtistSummaryResponse
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import retrofit2.HttpException

@Singleton
class ArtistRepository @Inject constructor(
    private val artistApi: ArtistApi,
    private val libraryApi: LibraryApi,
    private val database: AppDatabase,
    private val session: SessionDataStore
) {
    private val artistDao = database.artistDao()
    private val releaseDao = database.releaseDao()

    fun artist(id: Uuid) = combine(artistDao.observe(id), releaseDao.observeDiscography(id)) { artist, releases ->
        artist?.let {
            Artist(
                it.id,
                it.name,
                it.avatarUrl,
                it.followedAt != null,
                releases.map { row ->
                    val release = row.info
                    ArtistRelease(
                        release.id,
                        release.title,
                        release.coverUrl,
                        release.releaseType,
                        release.releaseDate,
                        release.songCount
                    )
                }
            )
        }
    }

    suspend fun refresh(id: Uuid) {
        session.accountMutex.withLock {
            if (session.user.first() == null) throw ArtistException(ArtistError.SESSION_ENDED)
            if (session.tokens.first() == null) throw ArtistException(ArtistError.SESSION_ENDED)
            val response = call { artistApi.getArtist(id) }
            database.withWriteTransaction {
                val summary =
                    ArtistSummaryResponse(
                        id,
                        response.name,
                        response.avatarUrl,
                        response.lastActivityAt,
                        response.updatedAt,
                        response.followedAt
                    )
                val credits = response.releases.flatMap { it.artists }.associateBy { it.id }
                database.storeArtists(credits.values.map { it.asEntity() }, listOf(summary.asEntity()))
                database.storeReleases(response.releases.map { it.asInfo() })
                for (release in response.releases) {
                    releaseDao.replaceArtists(release.id, release.credits())
                }
                releaseDao.removeStaleDiscographyCredits(id, response.releases.map { it.id })
            }
        }
    }

    suspend fun setFollowed(artist: Artist, followed: Boolean) {
        session.accountMutex.withLock {
            call {
                if (followed) {
                    libraryApi.followArtist(artist.id)
                } else {
                    libraryApi.unfollowArtist(artist.id)
                }
            }
            if (followed) {
                artistDao.markSaved(artist.id, Clock.System.now())
            } else {
                artistDao.clearMembership(artist.id)
            }
        }
    }

    private suspend fun <T> call(block: suspend () -> T): T {
        try {
            return block()
        } catch (exception: HttpException) {
            val error = when (exception.code()) {
                401 -> ArtistError.SESSION_ENDED
                403 -> ArtistError.FORBIDDEN
                404 -> ArtistError.NOT_FOUND
                else -> ArtistError.SERVER
            }
            throw ArtistException(error, exception)
        } catch (exception: SerializationException) {
            throw ArtistException(ArtistError.INVALID_RESPONSE, exception)
        } catch (exception: IOException) {
            throw ArtistException(ArtistError.NETWORK, exception)
        }
    }
}
