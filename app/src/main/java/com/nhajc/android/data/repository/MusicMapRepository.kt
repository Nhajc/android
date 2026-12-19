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
import com.nhajc.android.data.model.ArtistSummary
import com.nhajc.android.data.model.MusicMapArtistLink
import com.nhajc.android.data.model.MusicMapAssignmentCandidate
import com.nhajc.android.data.model.MusicMapDetail
import com.nhajc.android.data.model.MusicMapError
import com.nhajc.android.data.model.MusicMapException
import com.nhajc.android.data.model.MusicMapOverview
import com.nhajc.android.data.model.MusicMapPlaylist
import com.nhajc.android.data.model.MusicMapRegionStatus
import com.nhajc.android.data.model.MusicMapSettings
import com.nhajc.android.data.model.MusicRegion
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
    private val account: AccountSession,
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
    val settings: Flow<MusicMapSettings?> = account.activeAccountId.flatMapLatest { actor ->
        if (actor == null) {
            flowOf(null)
        } else {
            store.observeSettings(actor)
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
                        store.clear(old)
                    }
                }
                previous = actor
                if (actor != null) {
                    try {
                        refreshSettings()
                    } catch (
                        exception: CancellationException
                    ) {
                        throw exception
                    } catch (
                        exception: Exception
                    ) {
                        Log.w("MusicMap", "Music Map settings will sync when connected", exception)
                    }
                }
            }
        }
    }

    suspend fun regions(): List<MusicRegion> = withContext(Dispatchers.IO) { catalog.regions.map { it.model() } }

    suspend fun overview(days: Int): MusicMapOverview = account.withAccount(::sessionEnded) {
        val data = call { api.overview(period(days)) }
        if (data.version != catalog.version) throw MusicMapException(MusicMapError.CONFLICT)
        data.model()
    }

    suspend fun detail(code: String, days: Int, snapshot: String?): MusicMapDetail =
        account.withAccount(::sessionEnded) {
            call { api.detail(code, period(days), snapshot?.let(Uuid::parse)) }.model()
        }

    suspend fun refreshSettings() = account.withAccount(::sessionEnded) { actor ->
        val response = call { api.preferences() }
        applySettings(actor, response)
        if (response.enabled) {
            schedulePeriodic(actor.toString())
            if (dao.pending(actor).isNotEmpty()) enqueueSync(actor.toString())
        }
    }

    suspend fun setSettings(enabled: Boolean, code: String?) = account.withAccount(::sessionEnded) { actor ->
        val response = call { api.preferences(MusicPreferencesRequest(enabled, code)) }
        applySettings(actor, response)
        if (response.enabled) {
            schedulePeriodic(actor.toString())
        } else {
            work.cancelAllWorkByTag("music-map-$actor")
        }
    }

    private suspend fun applySettings(actor: Uuid, response: MusicPreferencesResponse) {
        val settings = response.model()
        // Persist the new consent before pruning the outbox so playback reads it after a restart.
        store.saveSettings(actor, settings)
        val epoch = settings.epoch
        if (!settings.enabled || epoch == null) {
            dao.clearEvents(actor)
        } else {
            dao.clearStaleEvents(actor, epoch)
        }
    }

    /** Called once by the same actual-playback callback that updates Library history. */
    suspend fun recordPlaybackStart(actor: Uuid, song: Uuid, startedAt: Instant) =
        account.withAccount(::sessionEnded) { current ->
            if (current != actor) return@withAccount
            val settings = store.getSettings(actor) ?: return@withAccount
            if (!settings.canContributeAt(startedAt)) return@withAccount

            dao.enqueue(
                MusicMapEventEntity(
                    id = Uuid.random(),
                    ownerId = actor,
                    songId = song,
                    confirmationId = requireNotNull(settings.confirmationId),
                    epoch = requireNotNull(settings.epoch),
                    startedAt = startedAt,
                    createdAt = startedAt
                )
            )
            enqueueSync(actor.toString())
        }

    suspend fun sync(owner: String) = account.withAccount(::sessionEnded) { actor ->
        if (actor.toString() != owner) return@withAccount
        val settingsResponse = call { api.preferences() }
        applySettings(actor, settingsResponse)
        if (!settingsResponse.enabled) return@withAccount
        while (true) {
            val rows = dao.pending(actor)
            if (rows.isEmpty()) break
            val events = rows.map {
                MusicListenRequest(it.id, it.songId, it.confirmationId, it.epoch, it.startedAt)
            }
            val response = call { api.listen(MusicListenBatch(events)) }
            val results = response.results.map { it.id }.toSet()
            val acknowledged = rows.map { it.id }.filter { it in results }
            if (acknowledged.isEmpty()) throw MusicMapException(MusicMapError.SERVER)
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

    suspend fun candidates(type: String, query: String): List<MusicMapAssignmentCandidate> = call {
        api.candidates(type, query.trim().take(100))
    }.map { MusicMapAssignmentCandidate(it.id, it.title) }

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

    private fun sessionEnded() = MusicMapException(MusicMapError.SESSION_ENDED)

    private suspend fun <T> call(block: suspend () -> T): T = networkCall(
        httpError = { error ->
            MusicMapException(
                when (error.code()) {
                    400 -> MusicMapError.INVALID_INPUT
                    401 -> MusicMapError.SESSION_ENDED
                    403 -> MusicMapError.FORBIDDEN
                    404 -> MusicMapError.NOT_FOUND
                    409 -> MusicMapError.CONFLICT
                    else -> MusicMapError.SERVER
                },
                error
            )
        },
        networkError = { MusicMapException(MusicMapError.NETWORK, it) },
        serializationError = { MusicMapException(MusicMapError.INVALID_RESPONSE, it) },
        block = block
    )
}

private fun MusicRegionResponse.model() = MusicRegion(code, name, centerLat, centerLon, west, south, east, north)

private fun MusicOverviewResponse.model() = MusicMapOverview(
    snapshotId?.toString(),
    stale,
    regions.map { MusicMapRegionStatus(it.code, it.intensity) }
)

private fun MusicPreferencesResponse.model() = MusicMapSettings(
    enabled = enabled,
    epoch = epoch,
    confirmationId = confirmationId,
    regionCode = regionCode,
    confirmedAt = confirmedAt,
    expiresAt = expiresAt
)

private fun MusicArtistResponse.model() = ArtistSummary(id, name, avatarUrl)

private fun MusicDetailResponse.model() = MusicMapDetail(
    region.name,
    asOf,
    stale,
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
    artists.map { MusicMapArtistLink(it.linkId, it.artist.model(), it.kind, it.note) },
    playlists.map { MusicMapPlaylist(it.id, it.title, it.coverUrl, it.owner) }
)
