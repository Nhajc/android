package com.nhajc.android.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.nhajc.android.data.datastore.SessionDataStore
import com.nhajc.android.data.model.AudioQuality
import com.nhajc.android.data.model.PlaySource
import com.nhajc.android.data.model.QueuePosition
import com.nhajc.android.data.model.Song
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
    private val session: SessionDataStore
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

    suspend fun play(songs: List<Song>, startIndex: Int, source: PlaySource? = null) {
        if (songs.isEmpty()) {
            return
        }

        val actor = session.activeAccountId.first() ?: return
        val player = player.filterNotNull().first()
        session.accountMutex.withLock {
            if (session.activeAccountId.first() != actor) return@withLock
            val quality = settingsRepository.audioQuality.first()

            queueRepository.replace(songs, source)
            val items = queueRepository.songs().map { it.asMediaItem(quality) }
            if (items.isEmpty()) return@withLock

            val index = startIndex.coerceIn(items.indices)
            queueRepository.savePosition(QueuePosition(index))
            player.setMediaItems(items.withPlaybackContext(actor, source), index, 0L)
            player.prepare()
            player.play()
        }
    }

    suspend fun shuffle(songs: List<Song>, source: PlaySource? = null) {
        if (songs.isEmpty()) {
            return
        }

        val player = player.filterNotNull().first()

        player.shuffleModeEnabled = true
        play(songs, songs.indices.random(), source)
    }

    private fun onConnected(controller: MediaController) {
        mutablePlayer.value = controller

        scope.launch {
            queueRepository.observeSongs().collect { songs ->
                val updated = songs.associateBy { it.id.toString() }
                for (index in 0 until controller.mediaItemCount) {
                    val item = controller.getMediaItemAt(index)
                    val song = updated[item.mediaId] ?: continue
                    val metadata = song.asMediaItem(AudioQuality.LOSSLESS).mediaMetadata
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

    private suspend fun restore(player: Player) = session.accountMutex.withLock {
        if (player.mediaItemCount > 0) return@withLock
        val actor = session.activeAccountId.first() ?: return@withLock
        val saved = queueRepository.saved()

        if (saved.songs.isEmpty()) {
            return@withLock
        }

        val quality = settingsRepository.audioQuality.first()
        val items = saved.songs.map { it.asMediaItem(quality) }

        val index = saved.position.index.coerceIn(items.indices)
        val position = saved.position.positionMs.coerceAtLeast(0)
        val continuingIndex = index.takeIf { saved.position.started && saved.position.index == index }
        player.setMediaItems(items.withPlaybackContext(actor, saved.source, continuingIndex), index, position)
    }
}
