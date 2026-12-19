package com.nhajc.android.playback

import android.content.ComponentName
import android.content.Context
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.nhajc.android.data.model.CollectionType
import com.nhajc.android.data.model.QueueState
import com.nhajc.android.data.model.Song
import com.nhajc.android.data.repository.AccountSession
import com.nhajc.android.data.repository.QueueRepository
import com.nhajc.android.data.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

@Singleton
class PlaybackController @Inject constructor(
    @ApplicationContext context: Context,
    private val queueRepository: QueueRepository,
    private val settingsRepository: SettingsRepository,
    private val session: AccountSession
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val mutablePlayer = MutableStateFlow<Player?>(null)
    val player: StateFlow<Player?> = mutablePlayer.asStateFlow()

    init {
        scope.launch {
            session.activeAccountId.combine(player) { actor, current -> actor to current }
                .collect { (actor, current) ->
                    if (current == null) return@collect
                    val previous = current.currentMediaItem?.playbackEntry()?.actor
                    if (actor == null || (previous != null && previous != actor)) {
                        current.stop()
                        current.clearMediaItems()
                    }
                }
        }
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()

        future.addListener(
            { onConnected(future.get()) },
            ContextCompat.getMainExecutor(context)
        )
    }

    suspend fun play(
        songs: List<Song>,
        startIndex: Int,
        collectionType: CollectionType? = null,
        collectionId: Uuid? = null
    ) {
        if (songs.isEmpty()) {
            return
        }

        val actor = session.activeAccountId.first() ?: return
        val player = player.filterNotNull().first()
        session.accountMutex.withLock {
            if (session.activeAccountId.first() != actor) return@withLock
            val quality = settingsRepository.audioQuality.first()

            queueRepository.replace(songs, collectionType, collectionId)
            val items = queueRepository.songs()
            if (items.isEmpty()) return@withLock

            val index = startIndex.coerceIn(items.indices)
            queueRepository.saveState(QueueState(items[index].position))
            player.setMediaItems(items.map { it.asMediaItem(actor, quality) }, index, 0L)
            player.prepare()
            player.play()
        }
    }

    suspend fun shuffle(songs: List<Song>, collectionType: CollectionType? = null, collectionId: Uuid? = null) {
        if (songs.isEmpty()) {
            return
        }

        val player = player.filterNotNull().first()

        player.shuffleModeEnabled = true
        play(songs, songs.indices.random(), collectionType, collectionId)
    }

    private fun onConnected(controller: MediaController) {
        mutablePlayer.value = controller

        scope.launch {
            queueRepository.observeSongs().collect { songs ->
                val updated = songs.associateBy { it.song.id.toString() }
                for (index in 0 until controller.mediaItemCount) {
                    val item = controller.getMediaItemAt(index)
                    val song = updated[item.mediaId]?.song ?: continue
                    val metadata = song.asMediaMetadata()
                    if (metadata != item.mediaMetadata) {
                        controller.replaceMediaItem(index, item.buildUpon().setMediaMetadata(metadata).build())
                    }
                }
            }
        }

        if (controller.mediaItemCount == 0) {
            scope.launch { restore(controller) }
        }
    }

    suspend fun removeSongs(ids: Set<Uuid>) {
        val current = player.value ?: return
        for (index in current.mediaItemCount - 1 downTo 0) {
            if (Uuid.parseOrNull(current.getMediaItemAt(index).mediaId) in ids) {
                current.removeMediaItem(index)
            }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun restore(player: Player) = session.accountMutex.withLock {
        if (player.mediaItemCount > 0) return@withLock
        val actor = session.activeAccountId.first() ?: return@withLock
        val saved = queueRepository.getQueue()

        if (saved.songs.isEmpty()) {
            return@withLock
        }

        val quality = settingsRepository.audioQuality.first()
        val queue = saved.asMediaItemsWithStartPosition(actor, quality)
        player.setMediaItems(queue.mediaItems, queue.startIndex, queue.startPositionMs)
    }
}
