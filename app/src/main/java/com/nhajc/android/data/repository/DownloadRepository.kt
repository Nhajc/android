package com.nhajc.android.data.repository

import android.content.Context
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
import androidx.room3.withWriteTransaction
import com.nhajc.android.BuildConfig
import com.nhajc.android.data.database.AppDatabase
import com.nhajc.android.data.database.model.ArtistEntity
import com.nhajc.android.data.database.model.DownloadChoice
import com.nhajc.android.data.database.model.SongArtistCrossRef
import com.nhajc.android.data.database.model.SongInfo
import com.nhajc.android.data.datastore.SessionDataStore
import com.nhajc.android.data.model.AppError
import com.nhajc.android.data.model.AppException
import com.nhajc.android.data.model.AudioQuality
import com.nhajc.android.data.model.OfflineItem
import com.nhajc.android.data.model.OfflineStatus
import com.nhajc.android.data.model.Song
import com.nhajc.android.downloads.OfflineDownloadService
import com.nhajc.android.playback.asMediaItem
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONObject

/** Media3's persistent index owns progress and cached bytes; Room owns display metadata. */
@OptIn(UnstableApi::class)
@Singleton
class DownloadRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val session: SessionDataStore,
    private val settings: SettingsRepository,
    client: OkHttpClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val provider = StandaloneDatabaseProvider(context)
    val cache = SimpleCache(File(context.filesDir, "offline-media"), NoOpCacheEvictor(), provider)
    private val upstream = OkHttpDataSource.Factory(client)
    val playbackDataSource = CacheDataSource.Factory().setCache(cache)
        .setUpstreamDataSourceFactory(upstream).setCacheWriteDataSinkFactory(null)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    val manager = DownloadManager(context, provider, cache, upstream, Executors.newFixedThreadPool(2))
    private val known = linkedMapOf<String, Download>()
    private val mutable = MutableStateFlow<List<OfflineItem>>(emptyList())
    val items: StateFlow<List<OfflineItem>> = mutable.asStateFlow()
    private var owner: String? = null
    private val initialized = CompletableDeferred<Unit>()

    init {
        manager.maxParallelDownloads = 2
        manager.setRequirements(Requirements(Requirements.NETWORK))
        manager.addListener(object : DownloadManager.Listener {
            override fun onInitialized(downloadManager: DownloadManager) {
                scope.launch {
                    val stored = try {
                        withContext(Dispatchers.IO) {
                            buildList {
                                downloadManager.downloadIndex.getDownloads().use { cursor ->
                                    while (cursor.moveToNext()) add(cursor.download)
                                }
                            }
                        }
                    } catch (exception: java.io.IOException) {
                        android.util.Log.e("Downloads", "Cannot restore download index", exception)
                        emptyList()
                    }
                    stored.forEach { known.putIfAbsent(it.request.id, it) }
                    publish()
                    stored.forEach(::syncRoom)
                    initialized.complete(Unit)
                }
            }

            override fun onDownloadChanged(
                downloadManager: DownloadManager,
                download: Download,
                finalException: Exception?
            ) {
                known[download.request.id] = download
                if (finalException != null) android.util.Log.w("Downloads", "Audio download failed", finalException)
                publish()
                syncRoom(download)
            }

            override fun onDownloadRemoved(downloadManager: DownloadManager, download: Download) {
                known.remove(download.request.id)
                publish()
                val metadata = metadata(download) ?: return
                if (metadata.optString("owner") == owner) {
                    val replacement = known.values.firstOrNull {
                        metadata(it)?.optString("owner") == owner &&
                            metadata(it)?.optString("song") == metadata.optString("song")
                    }
                    if (replacement != null) {
                        syncRoom(replacement)
                    } else {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                database.withWriteTransaction {
                                    database.songDao().clearFile(Uuid.parse(metadata.getString("song")))
                                    syncCollections()
                                }
                            }
                        }
                    }
                }
            }
        })
        scope.launch {
            combine(session.user, session.tokens) { user, tokens -> if (tokens != null) user?.id?.toString() else null }
                .distinctUntilChanged().collect { actor ->
                    val previous = owner
                    owner = actor
                    if (actor == null || (previous != null && previous != actor)) {
                        manager.pauseDownloads()
                        manager.removeAllDownloads()
                        withContext(Dispatchers.IO) {
                            database.withWriteTransaction {
                                database.songDao().clearAllFiles()
                                syncCollections()
                            }
                        }
                    }
                    if (actor != null) manager.resumeDownloads()
                    publish()
                    if (actor != null) known.values.forEach(::syncRoom)
                }
        }
        scope.launch {
            while (isActive) {
                delay(1000)
                manager.currentDownloads.forEach { known[it.request.id] = it }
                publish()
            }
        }
    }

    suspend fun enqueue(songs: List<Song>) {
        val actor = session.user.first()?.id?.toString() ?: throw AppException(AppError.SESSION_ENDED)
        if (session.tokens.first() == null) throw AppException(AppError.SESSION_ENDED)
        val quality = settings.downloadQuality.first().name.lowercase()
        withContext(Dispatchers.IO) {
            database.withWriteTransaction {
                for (song in songs.distinctBy { it.id }) {
                    database.artistDao().insertIfMissing(
                        song.artists.map {
                            ArtistEntity(it.id, it.name, searchText(it.name), it.avatarUrl, null)
                        }
                    )
                    database.songDao().insertIfMissing(
                        listOf(
                            SongInfo(
                                song.id, song.releaseId, song.releaseTitle,
                                song.coverUrl, song.title,
                                searchText(
                                    song.title
                                ),
                                song.trackNumber, song.durationSeconds,
                                if (song.isFavorite) Clock.System.now() else null
                            )
                        )
                    )
                    database.songDao().insertArtistsIfMissing(
                        song.artists.mapIndexed { index, artist ->
                            SongArtistCrossRef(song.id, artist.id, index)
                        }
                    )
                    database.songDao().setDownloadChoice(song.id, DownloadChoice.ALWAYS)
                }
            }
        }
        withContext(Dispatchers.Main.immediate) {
            owner = actor
            songs.distinctBy { it.id }.forEach { song ->
                // One quality per song; removing an old request also frees its cached bytes.
                known.values.filter {
                    metadata(it)?.optString("owner") == actor &&
                        metadata(it)?.optString("song") == song.id.toString() &&
                        metadata(it)?.optString("quality") != quality
                }.forEach { manager.removeDownload(it.request.id) }
                val id = "$actor/${song.id}/$quality"
                val data = JSONObject().put(
                    "owner",
                    actor
                ).put("song", song.id.toString()).put("title", song.title).put("quality", quality)
                val request = DownloadRequest.Builder(
                    id,
                    "${BuildConfig.BASE_URL}songs/${song.id}/audio/$quality".toUri()
                )
                    .setMimeType(if (quality == "lossless") MimeTypes.AUDIO_FLAC else MimeTypes.AUDIO_MP4)
                    .setCustomCacheKey(id).setData(data.toString().toByteArray(Charsets.UTF_8)).build()
                DownloadService.sendAddDownload(context, OfflineDownloadService::class.java, request, true)
            }
            manager.resumeDownloads()
        }
    }

    suspend fun retry(id: String) = withContext(Dispatchers.Main.immediate) {
        known[id]?.takeIf { metadata(it)?.optString("owner") == owner }?.let {
            DownloadService.sendAddDownload(context, OfflineDownloadService::class.java, it.request, true)
            manager.resumeDownloads()
        }
    }

    suspend fun remove(id: String) = withContext(Dispatchers.Main.immediate) {
        known[id]?.takeIf { metadata(it)?.optString("owner") == owner }?.let { download ->
            metadata(download)?.optString("song")?.let { song ->
                withContext(Dispatchers.IO) {
                    database.songDao().setDownloadChoice(Uuid.parse(song), DownloadChoice.NEVER)
                }
            }
            manager.removeDownload(id)
        }
    }

    suspend fun removeSongs(ids: Set<Uuid>) = withContext(Dispatchers.Main.immediate) {
        known.values.filter { metadata(it)?.optString("song")?.let(Uuid::parseOrNull) in ids }
            .map { it.request.id }.forEach { manager.removeDownload(it) }
    }

    suspend fun clearForLogout() = withContext(Dispatchers.Main.immediate) {
        owner = null
        manager.pauseDownloads()
        manager.removeAllDownloads()
        mutable.value = emptyList()
        withContext(Dispatchers.IO) {
            database.withWriteTransaction {
                database.songDao().clearAllFiles()
                syncCollections()
            }
        }
    }

    fun mediaItem(song: Song, quality: AudioQuality): MediaItem {
        val stored = known.values.firstOrNull { download ->
            val data = metadata(download)
            download.state == Download.STATE_COMPLETED && data?.optString("owner") == owner &&
                data?.optString("song") == song.id.toString()
        }
        return if (stored == null) {
            song.asMediaItem(quality)
        } else {
            song.asMediaItem(quality).buildUpon().setUri(stored.request.uri)
                .setCustomCacheKey(stored.request.customCacheKey).build()
        }
    }

    suspend fun mediaItems(songs: List<Song>, quality: AudioQuality): List<MediaItem> {
        initialized.await()
        if (session.tokens.first() == null) return emptyList()
        owner = session.user.first()?.id?.toString()
        return songs.map { mediaItem(it, quality) }
    }

    private fun metadata(download: Download): JSONObject? = runCatching {
        JSONObject(download.request.data.toString(Charsets.UTF_8))
    }.getOrNull()

    private fun publish() {
        mutable.value = known.values.mapNotNull { download ->
            val data = metadata(download) ?: return@mapNotNull null
            if (owner == null || data.optString("owner") != owner) return@mapNotNull null
            val id = Uuid.parseOrNull(data.optString("song")) ?: return@mapNotNull null
            val state = when (download.state) {
                Download.STATE_COMPLETED -> OfflineStatus.COMPLETED

                Download.STATE_DOWNLOADING -> OfflineStatus.DOWNLOADING

                Download.STATE_FAILED -> OfflineStatus.FAILED

                Download.STATE_STOPPED -> OfflineStatus.PAUSED

                Download.STATE_REMOVING -> OfflineStatus.REMOVING

                else -> if (manager.isWaitingForRequirements ||
                    manager.downloadsPaused
                ) {
                    OfflineStatus.PAUSED
                } else {
                    OfflineStatus.QUEUED
                }
            }
            OfflineItem(
                download.request.id,
                id,
                data.optString("title"),
                data.optString("quality"),
                state,
                download.percentDownloaded.toInt().coerceIn(0, 100)
            )
        }.sortedBy { it.title.lowercase() }
    }

    private fun syncRoom(download: Download) {
        val data = metadata(download) ?: return
        scope.launch {
            if (data.optString("owner") != owner) return@launch
            val id = Uuid.parseOrNull(data.optString("song")) ?: return@launch
            withContext(Dispatchers.IO) {
                database.withWriteTransaction {
                    database.songDao().setFileStarted(id, data.optString("quality"))
                    if (download.state == Download.STATE_COMPLETED) {
                        database.songDao().setDownloadedAt(
                            id,
                            kotlin.time.Instant.fromEpochMilliseconds(download.updateTimeMs)
                        )
                    }
                    syncCollections()
                }
            }
        }
    }

    private suspend fun syncCollections() {
        database.releaseDao().syncDownloadedAt()
        database.playlistDao().syncDownloadedAt()
    }
}
