package com.nhajc.android.ui.player.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import com.nhajc.android.data.model.LibraryException
import com.nhajc.android.data.repository.DownloadRepository
import com.nhajc.android.data.repository.LibraryRepository
import com.nhajc.android.playback.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.uuid.Uuid
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlayerViewModel @Inject constructor(
    playbackController: PlaybackController,
    private val libraryRepository: LibraryRepository,
    private val downloadRepository: DownloadRepository
) : ViewModel() {
    val player: StateFlow<Player?> = playbackController.player

    private val state = MutableStateFlow(PlayerUiState())

    private val songId = MutableStateFlow<Uuid?>(null)

    private val song = songId.flatMapLatest { id ->
        if (id == null) {
            flowOf(null)
        } else {
            libraryRepository.song(id)
        }
    }

    val uiState: StateFlow<PlayerUiState> = combine(
        state,
        song,
        downloadRepository.progress
    ) { current, song, progress ->
        current.copy(song = song, downloadProgress = song?.id?.let(progress::get))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlayerUiState())

    fun onSongChange(mediaId: String?) {
        songId.value = mediaId?.let { Uuid.parseOrNull(it) }
    }

    fun onFavoriteClick() {
        val current = uiState.value
        val song = current.song

        if (song == null || current.isUpdatingFavorite) {
            return
        }

        state.update { it.copy(isUpdatingFavorite = true, error = null) }

        viewModelScope.launch {
            try {
                libraryRepository.setFavorite(song, !song.isFavorited)
            } catch (exception: LibraryException) {
                state.update { it.copy(error = exception.error) }
            } finally {
                state.update { it.copy(isUpdatingFavorite = false) }
            }
        }
    }

    fun onDownloadClick() {
        val song = uiState.value.song ?: return

        viewModelScope.launch {
            downloadRepository.setSongDownloaded(song.id, !song.isDownloaded)
        }
    }

    fun onErrorShown() {
        state.update { it.copy(error = null) }
    }
}
