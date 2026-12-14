package com.nhajc.android.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.nhajc.android.data.model.Song
import com.nhajc.android.data.repository.QueueRepository
import com.nhajc.android.data.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Singleton
class PlaybackController @Inject constructor(
    @ApplicationContext context: Context,
    private val queueRepository: QueueRepository,
    private val settingsRepository: SettingsRepository,
    private val downloads: com.nhajc.android.data.repository.DownloadRepository,
    private val session: com.nhajc.android.data.datastore.SessionDataStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val mutablePlayer = MutableStateFlow<Player?>(null)
    val player: StateFlow<Player?> = mutablePlayer.asStateFlow()

    init {
        scope.launch {
            session.tokens.collect { tokens ->
                if (tokens == null) {
                    mutablePlayer.value?.stop()
                    mutablePlayer.value?.clearMediaItems()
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

    suspend fun play(songs: List<Song>, startIndex: Int) {
        if (songs.isEmpty()) {
            return
        }

        val player = player.filterNotNull().first()
        val quality = settingsRepository.audioQuality.first()
        val items = downloads.mediaItems(songs, quality)
        if (items.isEmpty()) return

        queueRepository.replace(songs)

        player.setMediaItems(items, startIndex, 0L)
        player.prepare()
        player.play()
    }

    suspend fun shuffle(songs: List<Song>) {
        if (songs.isEmpty()) {
            return
        }

        val player = player.filterNotNull().first()

        player.shuffleModeEnabled = true
        play(songs, songs.indices.random())
    }

    private fun onConnected(controller: MediaController) {
        mutablePlayer.value = controller

        scope.launch {
            queueRepository.observeSongs().collect { songs ->
                val updated = songs.associateBy { it.id.toString() }
                for (index in 0 until controller.mediaItemCount) {
                    val item = controller.getMediaItemAt(index)
                    val song = updated[item.mediaId] ?: continue
                    val metadata = song.asMediaItem(com.nhajc.android.data.model.AudioQuality.LOSSLESS).mediaMetadata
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

    suspend fun removeSongs(ids: Set<kotlin.uuid.Uuid>) {
        val current = player.value ?: return
        for (index in current.mediaItemCount - 1 downTo 0) {
            if (kotlin.uuid.Uuid.parseOrNull(current.getMediaItemAt(index).mediaId) in
                ids
            ) {
                current.removeMediaItem(index)
            }
        }
    }

    private suspend fun restore(player: Player) {
        if (session.tokens.first() == null) return
        val saved = queueRepository.saved()

        if (saved.songs.isEmpty()) {
            return
        }

        val quality = settingsRepository.audioQuality.first()
        val items = downloads.mediaItems(saved.songs, quality)
        if (items.isEmpty()) return

        player.setMediaItems(
            items,
            saved.position.index.coerceIn(items.indices),
            saved.position.positionMs.coerceAtLeast(0)
        )
    }
}
