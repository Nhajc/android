package com.nhajc.android.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nhajc.android.data.model.LibraryError
import com.nhajc.android.data.model.LibraryException
import com.nhajc.android.data.model.Song
import com.nhajc.android.data.repository.LibraryRepository
import com.nhajc.android.playback.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchSongActions(val updating: Set<Uuid> = emptySet(), val error: LibraryError? = null)

@HiltViewModel
class SearchPlaybackViewModel @Inject constructor(
    private val playbackController: PlaybackController,
    private val libraryRepository: LibraryRepository
) : ViewModel() {
    private val state = MutableStateFlow(SearchSongActions())
    val songActions = state.asStateFlow()

    fun play(songs: List<Song>, startIndex: Int) {
        viewModelScope.launch { playbackController.play(songs, startIndex) }
    }

    fun toggleFavorite(song: Song, onChanged: (Uuid, Instant?) -> Unit) {
        if (song.id in state.value.updating) return
        val favorite = !song.isFavorited
        state.update { it.copy(updating = it.updating + song.id, error = null) }
        viewModelScope.launch {
            try {
                libraryRepository.setFavorite(song, favorite)
                onChanged(song.id, if (favorite) Clock.System.now() else null)
            } catch (exception: LibraryException) {
                state.update { it.copy(error = exception.error) }
            } finally {
                state.update { it.copy(updating = it.updating - song.id) }
            }
        }
    }

    fun onErrorShown() {
        state.update { it.copy(error = null) }
    }
}
