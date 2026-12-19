package com.nhajc.android.ui.admin.releases

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nhajc.android.data.model.AdminError
import com.nhajc.android.data.model.AdminException
import com.nhajc.android.data.repository.AdminRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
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
class AdminReleasesViewModel @Inject constructor(private val repository: AdminRepository) : ViewModel() {
    private val state = MutableStateFlow(AdminReleasesUiState())
    val uiState = state.asStateFlow()
    private var searchJob: Job? = null

    fun refresh() = search(page = 0)

    fun loadMore() = search(page = state.value.page + 1)

    fun onQueryChange(value: String) {
        state.update { it.copy(query = value, releases = emptyList(), hasNext = false, error = null) }
        search(page = 0, wait = SEARCH_DELAY_MILLIS)
    }

    private fun search(page: Int, wait: Long = 0) {
        searchJob?.cancel()
        val keyword = state.value.query.trim()
        if (keyword.length > QUERY_LIMIT) {
            state.update { it.copy(loading = false, error = AdminError.INVALID_INPUT) }
            return
        }
        searchJob = viewModelScope.launch {
            state.update { it.copy(loading = true, error = null) }
            try {
                delay(wait)
                val result = repository.findReleases(keyword, page)
                currentCoroutineContext().ensureActive()
                state.update {
                    val loaded = if (page == 0) emptyList() else it.releases
                    it.copy(
                        releases = (loaded + result.content).distinctBy { release -> release.id },
                        page = page,
                        hasNext = result.hasNext
                    )
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                state.update { it.copy(error = (exception as? AdminException)?.error ?: AdminError.SERVER) }
            } finally {
                if (currentCoroutineContext().isActive) state.update { it.copy(loading = false) }
            }
        }
    }
}

private const val QUERY_LIMIT = 100
private const val SEARCH_DELAY_MILLIS = 350L
