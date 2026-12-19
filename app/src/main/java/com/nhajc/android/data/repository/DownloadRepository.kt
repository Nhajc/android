package com.nhajc.android.data.repository

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.room3.withWriteTransaction
import com.nhajc.android.data.database.AppDatabase
import com.nhajc.android.data.database.model.DownloadChoice
import com.nhajc.android.data.datastore.SessionDataStore
import com.nhajc.android.data.model.AudioQuality
import com.nhajc.android.download.SongDownloadService
import com.nhajc.android.playback.audioUrl
import com.nhajc.android.playback.downloadId
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val PROGRESS_INTERVAL_MS = 500L
private const val STOP_REASON_SIGNED_OUT = 1
private const val TAG = "DownloadRepository"

@OptIn(UnstableApi::class)
@Singleton
class DownloadRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val downloadManager: DownloadManager,
    private val downloadCache: Cache,
    private val database: AppDatabase,
    private val settingsRepository: SettingsRepository,
    private val session: SessionDataStore,
    private val artwork: OfflineArtwork
) {
    private val songDao = database.songDao()
    private val releaseDao = database.releaseDao()
    private val playlistDao = database.playlistDao()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val initialized = CompletableDeferred<Unit>()
    private val pendingAdds = mutableSetOf<String>()
    private val failedSongs = mutableSetOf<Uuid>()
    private var accountGeneration = 0
    private val artworkRefresh = MutableStateFlow(0)

    val progress: Flow<Map<Uuid, Float>> = flow {
        while (true) {
            emit(currentProgress())
            delay(PROGRESS_INTERVAL_MS)
        }
    }.distinctUntilChanged().flowOn(Dispatchers.Main)

    fun start() {
        downloadManager.addListener(StateListener())
        if (downloadManager.isInitialized) initialized.complete(Unit)

        scope.launch {
            initialized.await()
            session.activeAccountId.collectLatest { accountId ->
                session.accountMutex.withLock {
                    if (session.activeAccountId.first() != accountId) return@collectLatest
                    if (accountId == null) {
                        downloadManager.pauseDownloads()
                        downloadManager.setStopReason(null, STOP_REASON_SIGNED_OUT)
                    } else {
                        failedSongs.clear()
                        downloadManager.setStopReason(null, Download.STOP_REASON_NONE)
                        downloadManager.resumeDownloads()
                        if (downloadManager.currentDownloads.isNotEmpty()) startDownloadService()
                    }
                }
                if (accountId == null) return@collectLatest

                coroutineScope {
                    launch {
                        combine(
                            releaseDao.observeOfflineCoverUrls(),
                            playlistDao.observeOfflineCoverUrls(),
                            songDao.observeOfflineCoverUrls(),
                            artworkRefresh
                        ) { releases, playlists, songs, _ -> (releases + playlists + songs).distinct() }
                            .collectLatest { urls ->
                                for (url in urls.groupBy { it.substringBefore('?') }.values) {
                                    artwork.fetch(accountId, url.maxBy { it.substringAfter("X-Amz-Date=", "") })
                                }
                            }
                    }

                    launch {
                        combine(
                            settingsRepository.downloadQuality,
                            songDao.observeSelectedForDownload(),
                            songDao.observeDownloadedFiles()
                        ) { quality, selected, downloaded -> Triple(quality, selected, downloaded) }
                            .distinctUntilChanged()
                            .collect { withDownloadAccount(accountId) { reconcileDownloads() } }
                    }
                }
            }
        }
    }

    suspend fun setSongDownloaded(id: Uuid, isDownloaded: Boolean) = withDownloadAccount {
        if (id in activeSongIds()) return@withDownloadAccount
        val choice = if (isDownloaded) {
            DownloadChoice.ALWAYS
        } else {
            DownloadChoice.NEVER
        }

        songDao.setDownloadChoice(id, choice)
        if (isDownloaded) retryDownloads(setOf(id))
    }

    suspend fun setReleaseDownloaded(id: Uuid, isDownloaded: Boolean) = withDownloadAccount {
        val ids = songDao.songIdsForRelease(id).toSet()
        if (activeSongIds().any { it in ids }) return@withDownloadAccount
        database.withWriteTransaction {
            if (isDownloaded) {
                releaseDao.selectDownload(id, Clock.System.now())
                songDao.replaceReleaseChoices(id, DownloadChoice.NEVER, DownloadChoice.INHERIT)
            } else {
                releaseDao.setDownloadedAt(id, null)
            }
        }

        if (isDownloaded) retryDownloads(ids)
    }

    suspend fun setPlaylistDownloaded(id: Uuid, isDownloaded: Boolean) = withDownloadAccount {
        val ids = playlistDao.songIds(id).toSet()
        if (activeSongIds().any { it in ids }) return@withDownloadAccount
        database.withWriteTransaction {
            if (isDownloaded) {
                playlistDao.selectDownload(id, Clock.System.now())
                songDao.replacePlaylistChoices(id, DownloadChoice.NEVER, DownloadChoice.INHERIT)
            } else {
                playlistDao.setDownloadedAt(id, null)
            }
        }

        if (isDownloaded) retryDownloads(ids)
    }

    private suspend fun retryDownloads(ids: Set<Uuid>) {
        // The Room result can stay identical when the user retries a failed selection.
        failedSongs.removeAll(ids)
        reconcileDownloads()
    }

    suspend fun removeSongs(ids: Set<Uuid>): Unit = withContext(Dispatchers.Main.immediate) {
        if (ids.isEmpty()) return@withContext
        initialized.await()

        val index = downloadManager.downloadIndex
        val indexedIds = withContext(Dispatchers.IO) {
            try {
                buildSet {
                    index.getDownloads().use { cursor ->
                        while (cursor.moveToNext()) {
                            val download = cursor.download
                            if (download.quality() != null && download.songId() in ids) add(download.request.id)
                        }
                    }
                }
            } catch (exception: IOException) {
                Log.w(TAG, "Could not read the download index for removed songs", exception)
                ids.flatMap { id -> AudioQuality.entries.map { downloadId(id, it) } }.toSet()
            }
        }
        val activeIds = downloadManager.currentDownloads.map { it.request.id }
        val matchingIds = (pendingAdds + activeIds).filter { it.downloadSongId() in ids }
        (indexedIds + matchingIds).forEach(downloadManager::removeDownload)
        failedSongs.removeAll(ids)
    }

    // The caller holds the account lock until Room and the session have switched users.
    suspend fun clearForAccountChange() = withContext(Dispatchers.Main.immediate) {
        initialized.await()
        val idle = CompletableDeferred<Unit>()
        val listener = object : DownloadManager.Listener {
            override fun onIdle(downloadManager: DownloadManager) {
                idle.complete(Unit)
            }
        }

        downloadManager.addListener(listener)
        try {
            downloadManager.pauseDownloads()
            downloadManager.removeAllDownloads()
            idle.await()
        } finally {
            downloadManager.removeListener(listener)
        }

        accountGeneration++
        pendingAdds.clear()
        failedSongs.clear()
        withContext(Dispatchers.IO) {
            downloadCache.keys.forEach(downloadCache::removeResource)
        }
    }

    private suspend fun withDownloadAccount(action: suspend () -> Unit) {
        val accountId = session.activeAccountId.first() ?: return
        withDownloadAccount(accountId, action)
    }

    private suspend fun withDownloadAccount(accountId: Uuid, action: suspend () -> Unit) {
        session.accountMutex.withLock {
            if (session.activeAccountId.first() == accountId) action()
        }
    }

    private suspend fun reconcileDownloads() {
        val quality = settingsRepository.downloadQuality.first()
        val (selected, downloaded) = database.withWriteTransaction {
            songDao.observeSelectedForDownload().first().toSet() to songDao.observeDownloadedFiles().first()
        }
        val obsolete = downloaded.filterKeys { it !in selected }
        if (obsolete.isNotEmpty()) {
            for ((id, fileQuality) in obsolete) {
                downloadManager.removeDownload(downloadId(id, fileQuality))
            }
            database.withWriteTransaction {
                obsolete.keys.chunked(500).forEach { songDao.clearFiles(it) }
            }
        }

        val active = activeSongIds()
        val missing = selected.filter { it !in active && it !in failedSongs && downloaded[it] != quality }
        addDownloads(missing, quality)
    }

    private suspend fun addDownloads(ids: List<Uuid>, quality: AudioQuality) {
        if (ids.isEmpty()) return

        val index = downloadManager.downloadIndex
        val completed = withContext(Dispatchers.IO) {
            try {
                ids.mapNotNull { songId ->
                    index.getDownload(downloadId(songId, quality))
                        ?.takeIf { it.state == Download.STATE_COMPLETED }
                        ?.let { songId to it.updateTimeMs }
                }
            } catch (exception: IOException) {
                Log.w(TAG, "Could not read the download index", exception)
                emptyList()
            }
        }.toMap()
        for ((songId, completedAtMs) in completed) {
            onCompleted(songId, quality, completedAtMs)
        }

        val missing = ids.filter { it !in completed }
        for (songId in missing) {
            val id = downloadId(songId, quality)
            val request = DownloadRequest.Builder(id, audioUrl(songId, quality).toUri())
                .setCustomCacheKey(id)
                .build()
            pendingAdds.add(id)
            downloadManager.addDownload(request)
        }
        if (missing.isNotEmpty()) startDownloadService()
    }

    private suspend fun onCompleted(songId: Uuid, quality: AudioQuality, completedAtMs: Long) {
        if (songDao.observeSelectedForDownload(songId).first().isEmpty()) {
            downloadManager.removeDownload(downloadId(songId, quality))
            return
        }

        val oldQuality = songDao.fileQuality(songId)
        if (oldQuality == quality) return
        songDao.setFileDownloaded(songId, quality, Instant.fromEpochMilliseconds(completedAtMs))
        if (oldQuality != null) {
            downloadManager.removeDownload(downloadId(songId, oldQuality))
        }
    }

    private fun onFailed(songId: Uuid, quality: AudioQuality) {
        failedSongs += songId
        downloadManager.removeDownload(downloadId(songId, quality))
    }

    private fun activeSongIds(): Set<Uuid> = currentProgress().keys

    private fun startDownloadService() {
        try {
            DownloadService.start(context, SongDownloadService::class.java)
        } catch (exception: IllegalStateException) {
            Log.d(TAG, "Download service unavailable from the background", exception)
        }
    }

    private fun currentProgress(): Map<Uuid, Float> {
        val progress = mutableMapOf<Uuid, Float>()
        for (id in pendingAdds) {
            id.downloadSongId()?.let { progress[it] = 0f }
        }

        for (download in downloadManager.currentDownloads) {
            val songId = download.songId()

            if (songId == null || download.state == Download.STATE_REMOVING) {
                continue
            }

            progress[songId] = (download.percentDownloaded / 100f).coerceIn(0f, 1f)
        }

        return progress
    }

    private inner class StateListener : DownloadManager.Listener {
        override fun onInitialized(downloadManager: DownloadManager) {
            initialized.complete(Unit)
        }

        override fun onRequirementsStateChanged(
            downloadManager: DownloadManager,
            requirements: androidx.media3.exoplayer.scheduler.Requirements,
            notMetRequirements: Int
        ) {
            if (notMetRequirements == 0) artworkRefresh.update { it + 1 }
        }

        override fun onDownloadChanged(
            downloadManager: DownloadManager,
            download: Download,
            finalException: Exception?
        ) {
            val requestId = download.request.id
            val songId = download.songId()
            val quality = download.quality()
            val terminal = download.state == Download.STATE_COMPLETED || download.state == Download.STATE_FAILED
            if (!terminal || songId == null || quality == null) {
                pendingAdds.remove(requestId)
                return
            }
            val generation = accountGeneration
            // Keep the request active until Room reflects the terminal event.
            pendingAdds.add(requestId)

            scope.launch {
                session.accountMutex.withLock {
                    if (generation != accountGeneration) return@withLock
                    try {
                        if (download.state == Download.STATE_COMPLETED) {
                            onCompleted(songId, quality, download.updateTimeMs)
                        } else {
                            onFailed(songId, quality)
                        }
                    } finally {
                        pendingAdds.remove(requestId)
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
private fun Download.songId(): Uuid? = request.id.downloadSongId()

private fun String.downloadSongId(): Uuid? = Uuid.parseOrNull(substringBefore('/'))

@OptIn(UnstableApi::class)
private fun Download.quality(): AudioQuality? =
    AudioQuality.entries.firstOrNull { it.name == request.id.substringAfter('/') }
