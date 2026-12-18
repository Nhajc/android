package com.nhajc.android.data.repository

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.nhajc.android.data.database.AppDatabase
import com.nhajc.android.data.database.model.MusicMapEventEntity
import com.nhajc.android.data.datastore.MusicMapDataStore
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
import com.nhajc.android.data.network.networkCall
import com.nhajc.android.data.network.networkJson
import com.nhajc.android.workers.MusicMapSyncWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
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
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString

@Singleton
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class MusicMapRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: MusicMapApi,
    private val database: AppDatabase,
    private val account: SessionDataStore,
    private val store: MusicMapDataStore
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
            store.observePreferences(actor.toString()).map { it?.model(actor.toString()) }
        }
    }

    init {
        scope.launch {
            var previous: Uuid? = null
            account.activeAccountId.distinctUntilChanged().collectLatest { actor ->
                if (previous != null && previous != actor) {
                    val old = requireNotNull(previous)
                    work.cancelAllWorkByTag("music-map-$old")
                    account.accountMutex.withLock {
                        dao.clearEvents(old)
                        store.clear(old.toString())
                    }
                }
                previous = actor
                if (actor != null) {
                    try {
                        account.withAccount { current ->
                            if (current == actor) recoverPendingStart(actor)
                        }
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

    suspend fun overview(days: Int): MusicMapOverview = account.withAccount {
        val data = call { api.overview(period(days)) }
        if (data.version != catalog.version) throw AppException(AppError.CONFLICT)
        data.model()
    }

    suspend fun detail(code: String, days: Int, snapshot: String?): MusicMapDetail = account.withAccount {
        call { api.detail(code, period(days), snapshot?.let(Uuid::parse)) }.model()
    }

    suspend fun refreshPreferences() = account.withAccount { actor ->
        val response = call { api.preferences() }
        applyPreferences(actor, response)
        if (response.enabled) {
            schedulePeriodic(actor.toString())
            if (dao.pending(actor).isNotEmpty()) enqueueSync(actor.toString())
        }
    }

    suspend fun setPreferences(enabled: Boolean, code: String?) = account.withAccount { actor ->
        val response = call { api.preferences(MusicPreferencesRequest(enabled, code)) }
        applyPreferences(actor, response)
        if (response.enabled) {
            schedulePeriodic(actor.toString())
        } else {
            work.cancelAllWorkByTag("music-map-$actor")
        }
    }

    private suspend fun applyPreferences(actor: Uuid, response: MusicPreferencesResponse) {
        val owner = actor.toString()
        val old = store.preferences(owner)
        val reset = !response.enabled || old?.epoch != response.epoch
        // Persist revocation before touching Room; stale outbox rows can only be rejected by the server.
        store.savePreferences(owner, response, reset)
        if (reset) dao.clearEvents(actor)
    }

    /** Called once by the same actual-playback callback that updates Library history. */
    suspend fun recordPlaybackStart(actor: Uuid, song: Uuid, startedAt: Instant) = account.withAccount { current ->
        if (current != actor) return@withAccount
        val owner = actor.toString()
        recoverPendingStart(actor)
        val preferences = store.preferences(owner)?.model(owner) ?: return@withAccount
        if (!preferences.usable(startedAt)) return@withAccount
        val event = MusicListenRequest(
            Uuid.random(),
            song,
            Uuid.parse(requireNotNull(preferences.confirmationId)),
            Uuid.parse(requireNotNull(preferences.epoch)),
            startedAt
        )
        // Write intent first. A crash before/after enqueue replays the SAME event ID on startup.
        store.savePendingStart(owner, event)
        recoverPendingStart(actor)
    }

    private suspend fun recoverPendingStart(actor: Uuid) {
        val owner = actor.toString()
        val pending = store.pendingStart(owner) ?: return
        val preferences = store.preferences(owner)
        if (preferences?.enabled == true && preferences.epoch == pending.epoch) {
            dao.enqueue(
                MusicMapEventEntity(
                    id = pending.id,
                    ownerId = actor,
                    songId = pending.songId,
                    confirmationId = pending.confirmationId,
                    epoch = pending.epoch,
                    startedAt = pending.startedAt,
                    createdAt = pending.startedAt
                )
            )
            store.clearPendingStart(owner)
            enqueueSync(owner)
        } else {
            store.clearPendingStart(owner)
        }
    }

    suspend fun sync(owner: String) = account.withAccount { actor ->
        if (actor.toString() != owner) return@withAccount
        val pref = call { api.preferences() }
        applyPreferences(actor, pref)
        if (!pref.enabled) return@withAccount
        recoverPendingStart(actor)
        while (true) {
            val rows = dao.pending(actor)
            if (rows.isEmpty()) break
            val events = rows.map {
                MusicListenRequest(it.id, it.songId, it.confirmationId, it.epoch, it.startedAt)
            }
            val response = call { api.listen(MusicListenBatch(events)) }
            val acknowledged = response.results.map { it.id }.filter { id -> rows.any { it.id == id } }
            if (acknowledged.isEmpty()) throw AppException(AppError.SERVER)
            dao.acknowledge(actor, acknowledged)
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
    }.map { MusicMapCandidate(it.id, it.title, it.imageUrl) }

    suspend fun assignArtist(code: String, artist: Uuid, kind: String, note: String, link: Uuid?) = call {
        val body = MusicArtistAssignment(artist, kind, note.trim())
        if (link == null) api.assignArtist(code, body) else api.editArtist(code, link, body)
    }

    suspend fun removeArtist(link: Uuid) = call { api.removeArtist(link) }

    suspend fun playlists(code: String, ids: List<Uuid>) = call {
        api.playlists(code, MusicPlaylistAssignments(ids))
    }

    suspend fun rebuild() {
        call { api.rebuild() }
    }

    private fun period(days: Int): String {
        require(days == 7 || days == 30)
        return "${days}d"
    }

    private suspend fun <T> call(block: suspend () -> T): T = networkCall(
        httpError = { error ->
            AppException(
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
        },
        serializationError = { AppException(AppError.SERVER, it) },
        block = block
    )
}

private fun MusicRegionResponse.model() = MusicRegion(code, name, centerLat, centerLon, west, south, east, north)

private fun MusicOverviewResponse.model() = MusicMapOverview(
    version,
    snapshotId?.toString(),
    asOf,
    period,
    stale,
    regions.map { MusicRegionStatus(it.code, it.intensity, it.dataStatus) }
)

private fun MusicPreferencesResponse.model(actor: String) = MusicMapPreferences(
    actor,
    enabled,
    epoch?.toString(),
    confirmationId?.toString(),
    regionCode,
    confirmedAt,
    expiresAt
)

private fun MusicArtistResponse.model() = ArtistSummary(id, name, avatarUrl)

private fun MusicDetailResponse.model() = MusicMapDetail(
    region.model(), snapshotId?.toString(), asOf,
    period, stale, dataStatus, intensity,
    songs.map {
        Song(
            it.id,
            it.title,
            it.trackNumber,
            it.durationSeconds,
            it.artists.map { a -> a.model() },
            it.releaseId,
            it.releaseTitle,
            it.coverUrl
        )
    },
    artists.map { MusicArtistLink(it.linkId, it.artist.model(), it.kind, it.note) },
    playlists.map { MusicPlaylist(it.id, it.title, it.coverUrl, it.owner) }
)
