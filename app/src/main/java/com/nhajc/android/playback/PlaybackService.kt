package com.nhajc.android.playback

import android.content.Intent
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.room3.withWriteTransaction
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.nhajc.android.data.database.AppDatabase
import com.nhajc.android.data.datastore.SessionDataStore
import com.nhajc.android.data.model.PlaySourceType
import com.nhajc.android.data.model.QueuePosition
import com.nhajc.android.data.repository.DownloadRepository
import com.nhajc.android.data.repository.QueueRepository
import com.nhajc.android.data.repository.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient

@OptIn(UnstableApi::class)
@AndroidEntryPoint
class PlaybackService : MediaLibraryService() {
    @Inject
    lateinit var okHttpClient: OkHttpClient

    @Inject
    lateinit var downloadCache: Cache

    @Inject
    lateinit var queueRepository: QueueRepository

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var downloads: DownloadRepository

    @Inject
    lateinit var database: AppDatabase

    @Inject
    lateinit var account: SessionDataStore

    @Inject
    lateinit var musicMap: com.nhajc.android.data.repository.MusicMapRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var session: MediaLibrarySession? = null
    private val queueListener = QueueListener()

    override fun onCreate() {
        super.onCreate()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val dataSourceFactory = CacheDataSource.Factory()
            .setCache(downloadCache)
            .setUpstreamDataSourceFactory(OkHttpDataSource.Factory(okHttpClient))
            .setCacheWriteDataSinkFactory(null)

        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        player.addListener(queueListener)

        session = MediaLibrarySession.Builder(this, player, SessionCallback()).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player

        if (player != null) {
            savePosition(player)
        }

        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        val current = session

        if (current != null) {
            current.player.release()
            current.release()
        }

        session = null
        scope.cancel()

        super.onDestroy()
    }

    private fun savePosition(player: Player) {
        val entry = player.currentMediaItem?.playbackEntry() ?: return
        val position = QueuePosition(player.currentMediaItemIndex, player.currentPosition, queueListener.started)

        scope.launch {
            account.accountMutex.withLock {
                if (account.activeAccountId.first() != entry.actor) return@withLock
                if (player.currentMediaItem?.playbackEntry()?.id != entry.id) return@withLock
                queueRepository.savePosition(position)
            }
        }
    }

    private inner class QueueListener : Player.Listener {
        private var entryId: String? = null
        var started = false
            private set

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val entry = mediaItem?.playbackEntry()
            if (entry?.id != entryId || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                started =
                    entry != null && entry.continuing && reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED
                entryId = entry?.id
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val response = error.cause as? HttpDataSource.InvalidResponseCodeException ?: return
            // API 404 confirms a catalog takedown. Storage and network failures can be temporary.
            if (response.responseCode != 404 || response.headerFields.keys.none { it.equals("X-Request-ID", true) }) {
                return
            }
            val player = session?.player ?: return
            val item = player.currentMediaItem ?: return
            val songId = Uuid.parseOrNull(item.mediaId) ?: return
            val entry = item.playbackEntry() ?: return
            scope.launch {
                account.accountMutex.withLock {
                    if (account.activeAccountId.first() != entry.actor) return@withLock
                    database.songDao().delete(songId)
                    downloads.removeSongs(setOf(songId))
                    for (index in player.mediaItemCount - 1 downTo 0) {
                        if (player.getMediaItemAt(index).mediaId == item.mediaId) player.removeMediaItem(index)
                    }
                    if (player.mediaItemCount > 0 && player.playerError == error) player.prepare()
                }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) started = false
        }

        override fun onEvents(player: Player, events: Player.Events) {
            val startedNow = player.isPlaying && !started && recordStart(player.currentMediaItem)
            if (startedNow) started = true
            if (startedNow || events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_POSITION_DISCONTINUITY,
                    Player.EVENT_IS_PLAYING_CHANGED
                )
            ) {
                savePosition(player)
            }
        }

        private fun recordStart(item: MediaItem?): Boolean {
            val entry = item?.playbackEntry() ?: return false
            val songId = Uuid.parseOrNull(item.mediaId) ?: return false
            val time = Clock.System.now()
            scope.launch {
                try {
                    musicMap.recordPlaybackStart(entry.actor, songId, time)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    Log.e("MusicMap", "Unable to queue playback start", exception)
                }
                account.accountMutex.withLock {
                    if (account.activeAccountId.first() != entry.actor) return@withLock
                    database.withWriteTransaction {
                        val library = database.libraryDao()
                        library.playFavorite(songId, time)
                        library.playCredits(songId, time)
                        val source = entry.source
                        if (source != null) {
                            when (source.type) {
                                PlaySourceType.RELEASE -> library.playRelease(source.id, time)
                                PlaySourceType.PLAYLIST -> library.playPlaylist(source.id, time)
                            }
                        }
                    }
                }
            }
            return true
        }
    }

    private inner class SessionCallback : MediaLibrarySession.Callback {
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean
        ): ListenableFuture<MediaItemsWithStartPosition> {
            val future = SettableFuture.create<MediaItemsWithStartPosition>()

            scope.launch {
                account.accountMutex.withLock {
                    val actor = account.activeAccountId.first()
                    if (actor == null) {
                        future.setException(IllegalStateException("Sign in to resume playback"))
                        return@withLock
                    }
                    val saved = queueRepository.saved()
                    if (saved.songs.isEmpty()) {
                        future.setException(IllegalStateException("No saved queue"))
                        return@withLock
                    }
                    val quality = settingsRepository.audioQuality.first()
                    val items = saved.songs.map { it.asMediaItem(quality) }
                    val index = saved.position.index.coerceIn(items.indices)
                    val position = saved.position.positionMs.coerceAtLeast(0)
                    val continuingIndex = index.takeIf { saved.position.started && saved.position.index == index }
                    future.set(
                        MediaItemsWithStartPosition(
                            items.withPlaybackContext(actor, saved.source, continuingIndex),
                            index,
                            position
                        )
                    )
                }
            }

            return future
        }
    }
}
