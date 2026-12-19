package com.nhajc.android.ui.admin.artist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nhajc.android.data.model.AdminError
import com.nhajc.android.data.model.AdminException
import com.nhajc.android.data.repository.AdminRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@HiltViewModel
class AdminArtistViewModel @Inject constructor(private val repository: AdminRepository) : ViewModel() {
    private val state = MutableStateFlow(AdminArtistUiState())
    val uiState = state.asStateFlow()
    private var artistId: Uuid? = null
    private var loadJob: Job? = null

    /** Shows [saved] only on the first load; later loads refresh after returning to this page. */
    fun load(id: Uuid, saved: Boolean) {
        state.update { it.copy(saved = artistId == null && saved) }
        artistId = id
        refresh()
    }

    fun refresh() {
        val id = artistId ?: return
        if (state.value.busy) return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            state.update { it.copy(loading = it.artist == null, error = null) }
            try {
                val artist = repository.getArtist(id)
                state.update { it.copy(artist = artist) }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                state.update { it.copy(error = exception.adminError()) }
            } finally {
                if (currentCoroutineContext().isActive) state.update { it.copy(loading = false) }
            }
        }
    }

    fun onDeleteRequest(show: Boolean) {
        if (state.value.busy) return
        state.update { it.copy(confirmDelete = show, error = null) }
    }

    fun delete() {
        val id = artistId ?: return
        if (state.value.busy) return
        state.update { it.copy(busy = true, error = null, saved = false) }
        viewModelScope.launch {
            try {
                repository.deleteCatalog("artist", id, null)
                state.update { it.copy(confirmDelete = false, deleted = true) }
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
