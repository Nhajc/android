package com.nhajc.android.ui.admin.genres

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nhajc.android.data.model.AdminError
import com.nhajc.android.data.model.AdminException
import com.nhajc.android.data.model.AdminGenre
import com.nhajc.android.data.repository.AdminRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@HiltViewModel
class AdminGenresViewModel @Inject constructor(private val repository: AdminRepository) : ViewModel() {
    private val state = MutableStateFlow(AdminGenresUiState())
    val uiState = state.asStateFlow()
    private var started = false
    private var loadJob: Job? = null

    /** Shows [saved] only on the first load; later loads refresh after returning to this page. */
    fun load(saved: Boolean) {
        state.update { it.copy(saved = !started && saved) }
        started = true
        loadGenres(0)
    }

    fun refresh() = loadGenres(0)

    fun loadMore() = loadGenres(state.value.page + 1)

    fun onQueryChange(value: String) {
        state.update { it.copy(query = value) }
        loadGenres(0)
    }

    fun onDeleteRequest(genre: AdminGenre?) {
        if (state.value.busy) return
        state.update { it.copy(deletion = genre, error = null) }
    }

    fun delete() {
        val genre = state.value.deletion ?: return
        if (state.value.busy) return
        state.update { it.copy(busy = true, error = null, saved = false) }
        viewModelScope.launch {
            try {
                repository.deleteCatalog("genre", genre.id, null)
                state.update {
                    it.copy(
                        deletion = null,
                        saved = true,
                        genres = it.genres.filterNot { item -> item.id == genre.id }
                    )
                }
                loadGenres(0)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                state.update { it.copy(error = exception.adminError()) }
            } finally {
                state.update { it.copy(busy = false) }
            }
        }
    }

    private fun loadGenres(page: Int) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            state.update { it.copy(loading = true, error = null) }
            try {
                val result = repository.findGenres(state.value.query, page)
                state.update {
                    val loaded = if (page == 0) emptyList() else it.genres
                    it.copy(
                        genres = (loaded + result.content).distinctBy { genre -> genre.id },
                        page = page,
                        hasNext = result.hasNext
                    )
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                state.update { it.copy(error = exception.adminError()) }
            } finally {
                if (currentCoroutineContext().isActive) state.update { it.copy(loading = false) }
            }
        }
    }
}

private fun Exception.adminError() = (this as? AdminException)?.error ?: AdminError.SERVER
