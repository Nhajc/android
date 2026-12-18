package com.nhajc.android.data.repository

import android.content.Context
import android.util.Log
import androidx.room3.withWriteTransaction
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.nhajc.android.data.database.AppDatabase
import com.nhajc.android.data.database.MusicMapCache
import com.nhajc.android.data.database.MusicMapEventRow
import com.nhajc.android.data.database.MusicMapPreferenceRow
import com.nhajc.android.data.database.MusicMapProgressRow
import com.nhajc.android.data.database.MusicPlaybackState
import com.nhajc.android.data.datastore.SessionDataStore
import com.nhajc.android.data.model.AppError
import com.nhajc.android.data.model.AppException
import com.nhajc.android.data.model.ArtistSummary
import com.nhajc.android.data.model.MusicArtistLink
import com.nhajc.android.data.model.MusicMapCandidate
import com.nhajc.android.data.model.MusicMapDetail
import com.nhajc.android.data.model.MusicMapOverview
import com.nhajc.android.data.model.MusicMapPreferences
import com.nhajc.android.data.model.MusicPlaylist
import com.nhajc.android.data.model.MusicRegion
import com.nhajc.android.data.model.MusicRegionStatus
import com.nhajc.android.data.model.Song
import com.nhajc.android.data.network.MusicMapApi
import com.nhajc.android.data.network.model.MusicArtistAssignment
import com.nhajc.android.data.network.model.MusicArtistResponse
import com.nhajc.android.data.network.model.MusicCatalogResponse
import com.nhajc.android.data.network.model.MusicDetailResponse
import com.nhajc.android.data.network.model.MusicListenBatch
import com.nhajc.android.data.network.model.MusicListenRequest
import com.nhajc.android.data.network.model.MusicOverviewResponse
import com.nhajc.android.data.network.model.MusicPlaylistAssignments
import com.nhajc.android.data.network.model.MusicPreferencesRequest
import com.nhajc.android.data.network.model.MusicPreferencesResponse
import com.nhajc.android.data.network.model.MusicRegionResponse
import com.nhajc.android.data.network.networkJson
import com.nhajc.android.workers.MusicMapSyncWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import retrofit2.HttpException

@Singleton
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class MusicMapRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: MusicMapApi,
    private val database: AppDatabase,
    private val account: SessionDataStore
) {
    private val dao = database.musicMapDao()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val work by lazy { WorkManager.getInstance(context) }
    private val catalog by lazy {
        context.assets.open("music-map/catalog.json").bufferedReader().use {
            networkJson.decodeFromString<MusicCatalogResponse>(it.readText())
        }
    }
    val preferences: Flow<MusicMapPreferences?> = account.activeAccountId.flatMapLatest { actor ->
        if (actor == null) {
            flowOf(null)
        } else {
            dao.observePreferences(actor.toString()).map { row ->
                row?.let { networkJson.decodeFromString<MusicPreferencesResponse>(it.payload).model(actor.toString()) }
            }
        }
    }

    init {
        scope.launch {
            var previous: String? = null
            account.activeAccountId.map { it?.toString() }.distinctUntilChanged().collectLatest { actor ->
                if (previous != null && previous != actor) {
                    val old = requireNotNull(previous)
                    work.cancelAllWorkByTag("music-map-$old")
                    database.withWriteTransaction {
                        dao.clearEvents(old)
                        dao.clearProgress(old)
                        dao.clearPreferences(old)
                        dao.clearCache(old)
                    }
                }
                previous = actor
                if (actor != null) {
                    try {
                        refreshPreferences()
                    } catch (
                        exception: CancellationException
                    ) {
                        throw exception
                    } catch (
                        exception: Exception
                    ) {
                        Log.w("MusicMap", "Preferences will sync when connected", exception)
                    }
                }
            }
        }
    }

    suspend fun regions(): List<MusicRegion> = withContext(Dispatchers.IO) { catalog.regions.map { it.model() } }

    suspend fun overview(days: Int): MusicMapOverview = account.withAccount { owner ->
        val actor = owner.toString()
        val key = "overview-$days"
        try {
            val data = call { api.overview(period(days)) }
            if (data.version != catalog.version) throw AppException(AppError.CONFLICT)
            dao.cache(MusicMapCache(actor, key, networkJson.encodeToString(data)))
            data.model()
        } catch (error: AppException) {
            if (error.error != AppError.NETWORK && error.error != AppError.SERVER) throw error
            val cached = dao.cache(actor, key) ?: throw error
            networkJson.decodeFromString<MusicOverviewResponse>(cached.payload).model().copy(cached = true)
        }
    }

    suspend fun detail(code: String, days: Int, snapshot: String?): MusicMapDetail = account.withAccount { owner ->
        val actor = owner.toString()
        val key = "detail-$code-$days"
        try {
            val data = call { api.detail(code, period(days), snapshot) }
            dao.cache(MusicMapCache(actor, key, networkJson.encodeToString(data)))
            data.model()
        } catch (error: AppException) {
            if (error.error != AppError.NETWORK && error.error != AppError.SERVER) throw error
            val cached = dao.cache(actor, key) ?: throw error
            val data = networkJson.decodeFromString<MusicDetailResponse>(cached.payload)
            if (data.snapshotId != snapshot) throw error
            data.model().copy(cached = true)
        }
    }

    suspend fun refreshPreferences() = account.withAccount { actor ->
        val response = call { api.preferences() }
        applyPreferences(actor.toString(), response)
        if (response.enabled) {
            schedulePeriodic(actor.toString())
            if (dao.pending(actor.toString()).isNotEmpty()) enqueueSync(actor.toString())
        }
    }

    suspend fun setPreferences(enabled: Boolean, code: String?) = account.withAccount { actor ->
        val response = call { api.preferences(MusicPreferencesRequest(enabled, code)) }
        applyPreferences(actor.toString(), response)
        dao.clearCache(actor.toString())
        if (response.enabled) {
            schedulePeriodic(actor.toString())
        } else {
            work.cancelAllWorkByTag("music-map-$actor")
        }
    }

    private suspend fun applyPreferences(owner: String, response: MusicPreferencesResponse) {
        val old = dao.preferences(owner)?.let { networkJson.decodeFromString<MusicPreferencesResponse>(it.payload) }
        database.withWriteTransaction {
            if (!response.enabled || old?.epoch != response.epoch) {
                dao.clearEvents(owner)
                dao.clearProgress(owner)
            }
            dao.preferences(MusicMapPreferenceRow(owner, networkJson.encodeToString(response)))
        }
    }

    suspend fun prepareTracking(owner: String, song: String, continuing: Boolean): MusicPlaybackState? =
        account.withAccount { actor ->
            if (actor.toString() != owner) return@withAccount null
            val saved = dao.progress(owner)?.let { networkJson.decodeFromString<MusicPlaybackState>(it.payload) }
            val now = Clock.System.now()
            if (continuing && saved?.songId == song &&
                now.toEpochMilliseconds() - Instant.parse(saved.startedAt).toEpochMilliseconds() in 0..259_200_000
            ) {
                return@withAccount saved
            }
            val pref = dao.preferences(owner)?.let {
                networkJson.decodeFromString<MusicPreferencesResponse>(it.payload).model(owner)
            }
            MusicPlaybackState(
                owner,
                song,
                Uuid.random().toString(),
                now.toString(),
                epoch = pref?.takeIf { it.usable(now) }?.epoch,
                confirmationId = pref?.takeIf { it.usable(now) }?.confirmationId
            )
        }

    suspend fun saveTracking(progress: MusicPlaybackState, durationMs: Long): MusicPlaybackState =
        account.withAccount { actor ->
            if (actor.toString() != progress.owner) return@withAccount progress
            val owner = progress.owner
            val pref = dao.preferences(owner)?.let {
                networkJson.decodeFromString<MusicPreferencesResponse>(it.payload)
            }
            val threshold = minOf(30_000L, (durationMs + 1) / 2)
            val reached = !progress.emitted && durationMs > 0 && progress.elapsedMs >= threshold
            val next = if (reached) progress.copy(emitted = true) else progress
            var queued = false
            database.withWriteTransaction {
                if (reached && progress.epoch != null && progress.confirmationId != null &&
                    pref?.enabled == true && pref.epoch == progress.epoch
                ) {
                    val payload = MusicListenRequest(
                        progress.eventId,
                        progress.songId,
                        progress.confirmationId,
                        progress.epoch,
                        progress.startedAt,
                        progress.elapsedMs
                    )
                    dao.enqueue(
                        MusicMapEventRow(
                            progress.eventId,
                            owner,
                            networkJson.encodeToString(payload),
                            Clock.System.now().toEpochMilliseconds()
                        )
                    )
                    queued = true
                }
                val existing = dao.progress(owner)?.let { networkJson.decodeFromString<MusicPlaybackState>(it.payload) }
                if (existing == null || existing.eventId == next.eventId ||
                    Instant.parse(existing.startedAt) <= Instant.parse(next.startedAt)
                ) {
                    dao.progress(MusicMapProgressRow(owner, networkJson.encodeToString(next)))
                }
            }
            if (queued) enqueueSync(owner)
            next
        }

    suspend fun sync(owner: String) = account.withAccount { actor ->
        if (actor.toString() != owner) return@withAccount
        val pref = call { api.preferences() }
        applyPreferences(owner, pref)
        if (!pref.enabled) return@withAccount
        while (true) {
            val rows = dao.pending(owner)
            if (rows.isEmpty()) break
            val events = rows.map { networkJson.decodeFromString<MusicListenRequest>(it.payload) }
            val response = call { api.listen(MusicListenBatch(events)) }
            val acknowledged = response.results.map { it.id }.filter { id -> rows.any { it.id == id } }
            if (acknowledged.isEmpty()) throw AppException(AppError.SERVER)
            dao.acknowledge(owner, acknowledged)
        }
    }

    private fun enqueueSync(owner: String) {
        val request = OneTimeWorkRequestBuilder<MusicMapSyncWorker>()
            .setInputData(Data.Builder().putString("owner", owner).build())
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .addTag("music-map-$owner").build()
        work.enqueueUniqueWork("music-map-send-$owner", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    private fun schedulePeriodic(owner: String) {
        val request = PeriodicWorkRequestBuilder<MusicMapSyncWorker>(15, TimeUnit.MINUTES)
            .setInputData(Data.Builder().putString("owner", owner).build())
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .addTag("music-map-$owner").build()
        work.enqueueUniquePeriodicWork("music-map-periodic-$owner", ExistingPeriodicWorkPolicy.KEEP, request)
    }

    suspend fun candidates(type: String, query: String): List<MusicMapCandidate> = call {
        api.candidates(type, query.trim().take(100))
    }.map { MusicMapCandidate(Uuid.parse(it.id), it.title, it.imageUrl) }

    suspend fun assignArtist(code: String, artist: Uuid, kind: String, note: String, link: Uuid?) = call {
        val body = MusicArtistAssignment(artist.toString(), kind, note.trim())
        if (link == null) api.assignArtist(code, body) else api.editArtist(code, link.toString(), body)
    }

    suspend fun removeArtist(link: Uuid) = call { api.removeArtist(link.toString()) }

    suspend fun playlists(code: String, ids: List<Uuid>) = call {
        api.playlists(code, MusicPlaylistAssignments(ids.map { it.toString() }))
    }

    suspend fun rebuild() {
        call { api.rebuild() }
    }

    private fun period(days: Int): String {
        require(days == 7 || days == 30)
        return "${days}d"
    }

    private suspend fun <T> call(block: suspend () -> T): T = try {
        block()
    } catch (error: HttpException) {
        throw AppException(
            when (error.code()) {
                400 -> AppError.INVALID_INPUT
                401 -> AppError.SESSION_ENDED
                403 -> AppError.FORBIDDEN
                404 -> AppError.NOT_FOUND
                409 -> AppError.CONFLICT
                else -> AppError.SERVER
            },
            error
        )
    } catch (
        error: IOException
    ) {
        throw AppException(AppError.NETWORK, error)
    } catch (
        error: SerializationException
    ) {
        throw AppException(AppError.SERVER, error)
    }
}

private fun MusicRegionResponse.model() = MusicRegion(code, name, centerLat, centerLon, west, south, east, north)

private fun MusicOverviewResponse.model() = MusicMapOverview(
    version,
    snapshotId,
    asOf?.let(Instant::parse),
    period,
    stale,
    regions.map { MusicRegionStatus(it.code, it.intensity, it.dataStatus) }
)

private fun MusicPreferencesResponse.model(actor: String) = MusicMapPreferences(
    actor,
    enabled,
    epoch,
    confirmationId,
    regionCode,
    confirmedAt?.let(Instant::parse),
    expiresAt?.let(Instant::parse)
)

private fun MusicArtistResponse.model() = ArtistSummary(Uuid.parse(id), name, avatarUrl)

private fun MusicDetailResponse.model() = MusicMapDetail(
    region.model(), snapshotId, asOf?.let(Instant::parse),
    period, stale, dataStatus, intensity,
    songs.map {
        Song(
            Uuid.parse(it.id),
            it.title,
            it.trackNumber,
            it.durationSeconds,
            it.artists.map { a -> a.model() },
            Uuid.parse(it.releaseId),
            it.releaseTitle,
            it.coverUrl
        )
    },
    artists.map { MusicArtistLink(Uuid.parse(it.linkId), it.artist.model(), it.kind, it.note) },
    playlists.map { MusicPlaylist(Uuid.parse(it.id), it.title, it.coverUrl, it.owner) }
)
