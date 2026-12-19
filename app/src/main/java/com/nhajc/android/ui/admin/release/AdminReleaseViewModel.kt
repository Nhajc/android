package com.nhajc.android.ui.admin.release

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nhajc.android.data.model.AdminError
import com.nhajc.android.data.model.AdminException
import com.nhajc.android.data.model.AdminSong
import com.nhajc.android.data.model.ArtistSummary
import com.nhajc.android.data.repository.AdminRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@HiltViewModel
class AdminReleaseViewModel @Inject constructor(private val repository: AdminRepository) : ViewModel() {
    private val state = MutableStateFlow(AdminReleaseUiState())
    val uiState = state.asStateFlow()
    private var releaseId: Uuid? = null
    private var loadJob: Job? = null
    private var pickerJob: Job? = null

    /** Shows [saved] only on the first load; later loads refresh after returning to this page. */
    fun load(id: Uuid, saved: Boolean) {
        state.update { it.copy(saved = releaseId == null && saved) }
        releaseId = id
        refresh()
    }

    fun refresh() {
        val id = releaseId ?: return
        if (state.value.busy) return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            state.update { it.copy(loading = it.release == null, error = null) }
            try {
                val release = repository.getRelease(id)
                state.update { it.copy(release = release) }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                state.update { it.copy(error = exception.adminError()) }
            } finally {
                if (currentCoroutineContext().isActive) state.update { it.copy(loading = false) }
            }
        }
    }

    fun beginReorder() = state.update {
        it.copy(songOrder = it.release?.songs?.map { song -> song.id }, saved = false, error = null)
    }

    fun cancelReorder() = state.update { it.copy(songOrder = null, error = null) }

    fun moveSong(id: Uuid, targetId: Uuid) = state.update {
        val order = it.songOrder?.toMutableList() ?: return@update it
        val from = order.indexOf(id)
        val to = order.indexOf(targetId)
        if (from >= 0 && to >= 0 && from != to) order.add(to, order.removeAt(from))
        it.copy(songOrder = order)
    }

    fun saveOrder() {
        val snapshot = state.value
        val ids = snapshot.songOrder ?: return
        val release = snapshot.release ?: return
        runOperation {
            repository.reorderSongs(release.release.id, ids)
            val byId = release.songs.associateBy { it.id }
            state.update {
                it.copy(
                    songOrder = null,
                    saved = true,
                    release = release.copy(
                        songs = ids.mapIndexed { index, id -> requireNotNull(byId[id]).copy(trackNumber = index + 1) }
                    )
                )
            }
        }
    }

    fun editSong(song: AdminSong?) {
        if (state.value.busy) return
        state.update {
            it.copy(
                editingSong = song,
                songTitle = song?.title.orEmpty(),
                songDescription = song?.description.orEmpty(),
                songArtists = song?.artists.orEmpty(),
                pickerQuery = "",
                pickerArtists = emptyList(),
                error = null
            )
        }
        if (song != null) searchArtists(0)
    }

    fun onSongTitleChange(value: String) = state.update { it.copy(songTitle = value, error = null) }

    fun onSongDescriptionChange(value: String) = state.update { it.copy(songDescription = value, error = null) }

    fun onAddSongArtist(artist: ArtistSummary) = state.update {
        if (it.songArtists.size < MAX_ARTISTS && it.songArtists.none { item -> item.id == artist.id }) {
            it.copy(songArtists = it.songArtists + artist, error = null)
        } else {
            it
        }
    }

    fun onRemoveSongArtist(artist: ArtistSummary) = state.update {
        it.copy(songArtists = it.songArtists.filterNot { item -> item.id == artist.id }, error = null)
    }

    fun onMoveSongArtist(artist: ArtistSummary, offset: Int) = state.update {
        val credits = it.songArtists.toMutableList()
        val index = credits.indexOfFirst { item -> item.id == artist.id }
        if (index >= 0 && index + offset in credits.indices) credits.add(index + offset, credits.removeAt(index))
        it.copy(songArtists = credits, error = null)
    }

    fun onPickerQueryChange(value: String) {
        state.update {
            it.copy(pickerQuery = value, pickerArtists = emptyList(), morePickerArtists = false, error = null)
        }
        searchArtists(0, SEARCH_DELAY_MILLIS)
    }

    fun loadMoreArtists() = searchArtists(state.value.pickerPage + 1)

    fun saveSong() {
        val snapshot = state.value
        val releaseId = snapshot.release?.release?.id ?: return
        val song = snapshot.editingSong ?: return
        runOperation {
            repository.updateSong(
                releaseId,
                song.id,
                snapshot.songTitle,
                snapshot.songDescription,
                snapshot.songArtists
            )
            state.update { it.copy(editingSong = null, saved = true) }
            repository.refreshReleaseCache(releaseId)
            val updated = repository.getRelease(releaseId)
            state.update { it.copy(release = updated) }
        }
    }

    fun onDeleteReleaseRequest(show: Boolean) {
        if (state.value.busy) return
        state.update { it.copy(confirmDeleteRelease = show, error = null) }
    }

    fun onDeleteSongRequest(song: AdminSong?) {
        if (state.value.busy) return
        state.update { it.copy(deletingSong = song, error = null) }
    }

    fun delete() {
        val snapshot = state.value
        val releaseId = snapshot.release?.release?.id ?: return
        val song = snapshot.deletingSong
        runOperation {
            if (song != null) {
                repository.deleteCatalog("song", song.id, releaseId)
                state.update { it.copy(deletingSong = null, editingSong = null, saved = true) }
                repository.refreshReleaseCache(releaseId)
                val updated = repository.getRelease(releaseId)
                state.update { it.copy(release = updated) }
            } else if (snapshot.confirmDeleteRelease) {
                repository.deleteCatalog("release", releaseId, releaseId)
                state.update { it.copy(confirmDeleteRelease = false, deleted = true) }
            }
        }
    }

    private fun searchArtists(page: Int, wait: Long = 0) {
        pickerJob?.cancel()
        val keyword = state.value.pickerQuery.trim()
        if (keyword.length > QUERY_LIMIT) {
            state.update { it.copy(loadingPicker = false, error = AdminError.INVALID_INPUT) }
            return
        }
        pickerJob = viewModelScope.launch {
            state.update { it.copy(loadingPicker = true, error = null) }
            try {
                delay(wait)
                val result = repository.findArtists(keyword, page)
                currentCoroutineContext().ensureActive()
                state.update {
                    val loaded = if (page == 0) emptyList() else it.pickerArtists
                    it.copy(
                        pickerArtists = (loaded + result.content).distinctBy { artist -> artist.id },
                        pickerPage = page,
                        morePickerArtists = result.hasNext
                    )
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                state.update { it.copy(error = exception.adminError()) }
            } finally {
                if (currentCoroutineContext().isActive) state.update { it.copy(loadingPicker = false) }
            }
        }
    }

    private fun runOperation(action: suspend () -> Unit) {
        if (state.value.busy) return
        state.update { it.copy(busy = true, error = null, saved = false) }
        viewModelScope.launch {
            try {
                action()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                state.update { it.copy(error = exception.adminError()) }
            } finally {
                state.update { it.copy(busy = false) }
            }
        }
    }
}

private fun Exception.adminError() = (this as? AdminException)?.error ?: AdminError.SERVER

private const val MAX_ARTISTS = 20
private const val QUERY_LIMIT = 100
private const val SEARCH_DELAY_MILLIS = 350L
