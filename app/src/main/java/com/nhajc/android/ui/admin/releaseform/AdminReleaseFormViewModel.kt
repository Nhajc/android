package com.nhajc.android.ui.admin.releaseform

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nhajc.android.data.model.AdminError
import com.nhajc.android.data.model.AdminException
import com.nhajc.android.data.model.AdminValidation
import com.nhajc.android.data.model.ArtistSummary
import com.nhajc.android.data.model.ReleaseDraft
import com.nhajc.android.data.model.ReleaseType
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
class AdminReleaseFormViewModel @Inject constructor(private val repository: AdminRepository) : ViewModel() {
    private val state = MutableStateFlow(AdminReleaseFormUiState())
    val uiState = state.asStateFlow()
    private var started = false
    private var releaseId: Uuid? = null
    private var releaseLoaded = false
    private var releaseJob: Job? = null
    private var genreJob: Job? = null
    private var pickerJob: Job? = null

    /** Loads the form once; [id] is null for a new release. */
    fun start(id: Uuid?) {
        if (started) return
        started = true
        releaseId = id
        state.update { it.copy(editing = id != null) }
        retry()
    }

    fun retry() {
        if (releaseId != null && !releaseLoaded) loadRelease()
        loadGenres(0)
        searchArtists(0)
    }

    fun loadMoreGenres() = loadGenres(state.value.genrePage + 1)

    fun loadMoreArtists() = searchArtists(state.value.pickerPage + 1)

    fun onTitleChange(value: String) = updateDraft { it.copy(title = value) }

    fun onDateChange(value: String) = updateDraft { it.copy(date = value) }

    fun onTypeChange(value: ReleaseType) = updateDraft { it.copy(type = value) }

    fun onToggleGenre(id: Uuid) = state.update {
        val selected = it.draft.genreIds
        val ids = if (id in selected) selected - id else selected + id
        if (ids.size > MAX_SELECTIONS) {
            it.copy(error = AdminError.TOO_MANY_SELECTIONS)
        } else {
            it.copy(draft = it.draft.copy(genreIds = ids), error = null)
        }
    }

    fun onAddArtist(artist: ArtistSummary) = state.update {
        val selected = it.draft.artists
        when {
            selected.any { item -> item.id == artist.id } -> it
            selected.size == MAX_SELECTIONS -> it.copy(error = AdminError.TOO_MANY_SELECTIONS)
            else -> it.copy(draft = it.draft.copy(artists = selected + artist), error = null)
        }
    }

    fun onRemoveArtist(id: Uuid) = updateDraft { draft ->
        draft.copy(artists = draft.artists.filterNot { it.id == id })
    }

    fun onMoveArtist(id: Uuid, offset: Int) = state.update {
        val selected = it.draft.artists.toMutableList()
        val from = selected.indexOfFirst { artist -> artist.id == id }
        val to = from + offset
        if (from in selected.indices && to in selected.indices) selected.add(to, selected.removeAt(from))
        it.copy(draft = it.draft.copy(artists = selected))
    }

    fun onPickerQueryChange(value: String) {
        state.update {
            it.copy(pickerQuery = value, pickerArtists = emptyList(), morePickerArtists = false, error = null)
        }
        searchArtists(0, SEARCH_DELAY_MILLIS)
    }

    fun onImageSelected(uri: Uri) = runOperation {
        val file = repository.inspectFile(uri, true)
        state.update { it.copy(draft = it.draft.copy(image = file)) }
    }

    fun onImageRemoved() = updateDraft { it.copy(image = null) }

    fun save() {
        val draft = state.value.draft
        AdminValidation.release(draft)?.let { invalid ->
            state.update { it.copy(error = invalid) }
            return
        }
        runOperation {
            val id = releaseId
            if (id != null) {
                repository.updateRelease(id, draft)
                repository.refreshReleaseCache(id)
                state.update { it.copy(savedId = id) }
            } else {
                val release = repository.createRelease(draft)
                state.update { it.copy(savedId = release.release.id) }
            }
        }
    }

    private fun updateDraft(change: (ReleaseDraft) -> ReleaseDraft) =
        state.update { it.copy(draft = change(it.draft), error = null) }

    private fun loadRelease() {
        val id = releaseId ?: return
        releaseJob?.cancel()
        releaseJob = viewModelScope.launch {
            state.update { it.copy(loadingRelease = true, error = null) }
            try {
                val detail = repository.getRelease(id)
                state.update {
                    it.copy(
                        currentCoverUrl = detail.release.coverUrl,
                        draft = ReleaseDraft(
                            detail.release.title,
                            detail.release.releaseType,
                            detail.release.releaseDate.toString(),
                            detail.release.artists,
                            detail.genreIds
                        )
                    )
                }
                releaseLoaded = true
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                state.update { it.copy(error = exception.adminError()) }
            } finally {
                if (currentCoroutineContext().isActive) state.update { it.copy(loadingRelease = false) }
            }
        }
    }

    private fun loadGenres(page: Int) {
        genreJob?.cancel()
        genreJob = viewModelScope.launch {
            state.update { it.copy(loadingGenres = true, error = null) }
            try {
                val result = repository.findGenres(null, page)
                state.update {
                    val loaded = if (page == 0) emptyList() else it.genres
                    it.copy(
                        genres = (loaded + result.content).distinctBy { genre -> genre.id },
                        genrePage = page,
                        moreGenres = result.hasNext
                    )
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                state.update { it.copy(error = exception.adminError()) }
            } finally {
                if (currentCoroutineContext().isActive) state.update { it.copy(loadingGenres = false) }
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
        state.update { it.copy(busy = true, error = null) }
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

private const val MAX_SELECTIONS = 20
private const val QUERY_LIMIT = 100
private const val SEARCH_DELAY_MILLIS = 350L
