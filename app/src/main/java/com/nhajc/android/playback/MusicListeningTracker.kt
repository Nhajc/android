package com.nhajc.android.playback

import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.nhajc.android.data.database.MusicPlaybackState
import com.nhajc.android.data.repository.MusicMapRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Uses monotonic elapsed time, never player.currentPosition (seeking is not listening). */
@OptIn(UnstableApi::class)
internal class MusicListeningTracker(private val repository: MusicMapRepository, private val scope: CoroutineScope) {
    private var key: String? = null
    private var generation = 0
    private var pending = 0L
    private var lastTick = SystemClock.elapsedRealtime()
    private var playing = false
    private var progress: MusicPlaybackState? = null
    private var duration = 0L
    private var loading: Job? = null
    private var ended = false

    fun attach(player: Player) {
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                update(player)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) update(player, forceNew = true)
            }
        })
        scope.launch {
            while (isActive) {
                delay(1000)
                update(player)
            }
        }
    }

    private fun consume() {
        val now = SystemClock.elapsedRealtime()
        if (playing) pending += (now - lastTick).coerceAtLeast(0)
        lastTick = now
    }

    private fun persist() {
        val state = progress ?: return
        val updated = state.copy(elapsedMs = state.elapsedMs + pending)
        pending = 0
        progress = updated
        val capturedGeneration = generation
        val capturedDuration = duration
        scope.launch {
            try {
                val saved = repository.saveTracking(updated, capturedDuration)
                if (generation == capturedGeneration && progress?.eventId == saved.eventId) {
                    progress = progress?.let { it.copy(emitted = it.emitted || saved.emitted) }
                }
            } catch (
                error: CancellationException
            ) {
                throw error
            } catch (
                error: Exception
            ) {
                Log.w("MusicMapTracker", "Listening progress could not be saved", error)
            }
        }
    }

    private fun update(player: Player, forceNew: Boolean = false) {
        consume()
        val item = player.currentMediaItem
        val entry = item?.playbackEntry()
        val restarting = ended && player.isPlaying
        if (key != entry?.id || forceNew || restarting) {
            persist()
            loading?.cancel()
            generation++
            val token = generation
            key = entry?.id
            progress = null
            pending = 0
            duration = 0
            if (entry != null) {
                loading = scope.launch {
                    try {
                        val state = repository.prepareTracking(
                            entry.actor.toString(),
                            item.mediaId,
                            entry.continuing && !forceNew && !restarting
                        )
                        if (generation == token) {
                            progress = state
                            duration = player.duration.takeIf { it > 0 } ?: 0
                            persist()
                        }
                    } catch (
                        error: CancellationException
                    ) {
                        throw error
                    } catch (
                        error: Exception
                    ) {
                        Log.w("MusicMapTracker", "Could not initialize listening contribution", error)
                    }
                }
            }
        }
        playing = player.isPlaying
        ended = player.playbackState == Player.STATE_ENDED || (ended && !playing)
        duration = player.duration.takeIf { it > 0 } ?: duration
        persist()
    }
}
