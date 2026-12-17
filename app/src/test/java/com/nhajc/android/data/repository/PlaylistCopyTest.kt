package com.nhajc.android.data.repository

import com.nhajc.android.data.model.AppError
import com.nhajc.android.data.model.AppException
import com.nhajc.android.data.network.model.PlaylistRequest
import com.nhajc.android.data.network.model.PlaylistSummaryResponse
import com.nhajc.android.data.network.model.UserSummaryResponse
import java.io.IOException
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class PlaylistCopyTest {
    private val first = Uuid.random()
    private val missing = Uuid.random()
    private val last = Uuid.random()
    private val request = PlaylistRequest("My playlist (copy)", true, listOf(first, missing, last))
    private val removed = mutableListOf<Set<Uuid>>()
    private val requests = mutableListOf<PlaylistRequest>()

    @Test
    fun retriesWithTheRemainingSongsInOrder() = runBlocking {
        val copy = createPlaylistCopy(request, { removed += it }) {
            requests += it
            if (requests.size == 1) throw notFound(missing)
            summary(it)
        }

        assertEquals(listOf(setOf(missing)), removed)
        assertEquals(listOf(request, request.copy(songIds = listOf(first, last))), requests)
        assertEquals(listOf(first, last), copy.second)
        assertEquals(2, copy.first.songCount)
    }

    @Test
    fun reportsWhenAllSongsAreUnavailable() = runBlocking {
        val error = runCatching {
            createPlaylistCopy(request, { removed += it }) {
                requests += it
                throw notFound(first, missing, last)
            }
        }.exceptionOrNull() as AppException

        assertEquals(AppError.PLAYLIST_SONGS_UNAVAILABLE, error.error)
        assertEquals(listOf(request), requests)
        assertEquals(listOf(setOf(first, missing, last)), removed)
    }

    @Test
    fun removesNewlyMissingSongsFromTheRetryAndStops() = runBlocking {
        val retryError = notFound(last)
        val error = runCatching {
            createPlaylistCopy(request, { removed += it }) {
                requests += it
                if (requests.size == 1) throw notFound(missing)
                throw retryError
            }
        }.exceptionOrNull()

        assertSame(retryError, error)
        assertEquals(listOf(setOf(missing), setOf(last)), removed)
        assertEquals(2, requests.size)
    }

    @Test
    fun leavesThePlaylistUntouchedForOtherFailures() = runBlocking {
        val failures = listOf(
            httpNotFound("{}"),
            httpNotFound("""{"songIds":["invalid"]}"""),
            notFound(missing, Uuid.random()),
            IOException("Connection failed")
        )
        for (failure in failures) {
            val error = runCatching {
                createPlaylistCopy(request, { removed += it }) {
                    requests += it
                    throw failure
                }
            }.exceptionOrNull()
            assertSame(failure, error)
        }

        assertEquals(emptyList<Set<Uuid>>(), removed)
        assertEquals(failures.size, requests.size)
    }

    @Test
    fun stillCopiesAnOriginallyEmptyPlaylist() = runBlocking {
        val empty = request.copy(songIds = emptyList())
        val copy = createPlaylistCopy(empty, { removed += it }) {
            requests += it
            summary(it)
        }

        assertEquals(listOf(empty), requests)
        assertEquals(emptyList<Uuid>(), copy.second)
        assertEquals(emptyList<Set<Uuid>>(), removed)
    }

    private fun summary(request: PlaylistRequest) = PlaylistSummaryResponse(
        id = Uuid.random(),
        title = request.title,
        coverUrl = null,
        isPrivate = request.isPrivate,
        owner = UserSummaryResponse(Uuid.random(), "owner", null),
        songCount = request.songIds.size,
        lastActivityAt = null,
        updatedAt = Instant.fromEpochMilliseconds(0)
    )

    private fun notFound(vararg ids: Uuid): HttpException {
        val songIds = ids.joinToString(",") { "\"$it\"" }
        return httpNotFound("""{"status":404,"detail":"Song not found.","songIds":[$songIds]}""")
    }

    private fun httpNotFound(body: String) =
        HttpException(Response.error<PlaylistSummaryResponse>(404, body.toResponseBody()))
}
