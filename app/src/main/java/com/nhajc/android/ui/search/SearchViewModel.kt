package com.nhajc.android.ui.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nhajc.android.data.model.ItemType
import com.nhajc.android.data.model.LibraryException
import com.nhajc.android.data.model.SearchError
import com.nhajc.android.data.model.SearchException
import com.nhajc.android.data.model.SearchItem
import com.nhajc.android.data.model.Song
import com.nhajc.android.data.model.category
import com.nhajc.android.data.repository.LibraryRepository
import com.nhajc.android.data.repository.SearchRepository
import com.nhajc.android.playback.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val QUERY_KEY = "searchQuery"
private const val CATEGORY_KEY = "searchCategory"
private const val QUERY_DEBOUNCE_MILLIS = 350L

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val repository: SearchRepository,
    private val libraryRepository: LibraryRepository,
    private val playbackController: PlaybackController,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {
    private val state = MutableStateFlow(
        SearchUiState(
            query = savedStateHandle.get<String>(QUERY_KEY).orEmpty(),
            category = savedStateHandle.get<String>(CATEGORY_KEY)?.let(ItemType::valueOf)
        )
    )
    val uiState = state.asStateFlow()
    private var searchJob: Job? = null
    private val favoriteUpdates = mutableMapOf<Uuid, Instant?>()

    init {
        submit()
    }

    fun play(song: Song) {
        val songs = state.value.items.filterIsInstance<Song>()
        val index = songs.indexOfFirst { it.id == song.id }
        if (index >= 0) {
            viewModelScope.launch { playbackController.play(songs, index) }
        }
    }

    fun toggleFavorite(song: Song) {
        val current = state.value
        if (song.id in current.updatingFavorites) return
        val currentSong = current.items.filterIsInstance<Song>().firstOrNull { it.id == song.id } ?: return
        val favorite = !currentSong.isFavorited
        state.update { it.copy(updatingFavorites = it.updatingFavorites + song.id, favoriteError = null) }
        viewModelScope.launch {
            try {
                libraryRepository.setFavorite(currentSong, favorite)
                favoriteUpdates[song.id] = if (favorite) Clock.System.now() else null
                state.update { it.copy(items = it.items.map { item -> item.withUpdatedFavorite() }) }
            } catch (exception: LibraryException) {
                state.update { it.copy(favoriteError = exception.error) }
            } finally {
                state.update { it.copy(updatingFavorites = it.updatingFavorites - song.id) }
            }
        }
    }

    fun onFavoriteErrorShown() {
        state.update { it.copy(favoriteError = null) }
    }

    fun updateQuery(query: String) {
        savedStateHandle[QUERY_KEY] = query
        search(state.value.copy(query = query), QUERY_DEBOUNCE_MILLIS)
    }

    fun selectCategory(category: ItemType?) {
        if (state.value.category == category) return
        savedStateHandle[CATEGORY_KEY] = category?.name
        search(state.value.copy(category = category), 0)
    }

    fun submit() = search(state.value, 0)

    fun retry() {
        val current = state.value
        if (current.items.isNotEmpty() && current.hasNext) loadMore() else submit()
    }

    private fun search(snapshot: SearchUiState, waitMillis: Long) {
        searchJob?.cancel()
        favoriteUpdates.clear()
        val query = snapshot.query.trim()
        val valid = query.isNotEmpty() && query.length <= 100
        state.value = snapshot.copy(
            items = emptyList(),
            isLoading = valid,
            isLoadingMore = false,
            hasSearched = query.isNotEmpty(),
            page = 0,
            hasNext = false,
            error = if (query.length > 100) SearchError.INVALID_QUERY else null
        )
        if (!valid) return
        searchJob = viewModelScope.launch {
            try {
                delay(waitMillis)
                val result = repository.search(query, snapshot.category)
                currentCoroutineContext().ensureActive()
                val items = result.content.map { it.withUpdatedFavorite() }
                state.update { it.copy(items = items, hasNext = result.hasNext, isLoading = false) }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                currentCoroutineContext().ensureActive()
                state.update { it.copy(isLoading = false, error = exception.searchError()) }
            }
        }
    }

    fun loadMore() {
        val snapshot = state.value
        if (snapshot.isLoading || snapshot.isLoadingMore || !snapshot.hasNext) return
        state.value = snapshot.copy(isLoadingMore = true, error = null)
        searchJob = viewModelScope.launch {
            try {
                val page = snapshot.page + 1
                val result = repository.search(snapshot.query.trim(), snapshot.category, page)
                currentCoroutineContext().ensureActive()
                val items = result.content.map { it.withUpdatedFavorite() }
                state.update {
                    it.copy(
                        items = (it.items + items).distinctBy { item -> item.category to item.id },
                        page = page,
                        hasNext = result.hasNext,
                        isLoadingMore = false
                    )
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                currentCoroutineContext().ensureActive()
                state.update { it.copy(isLoadingMore = false, error = exception.searchError()) }
            }
        }
    }

    private fun SearchItem.withUpdatedFavorite(): SearchItem {
        if (this !is Song || id !in favoriteUpdates) return this
        return copy(favoritedAt = favoriteUpdates[id])
    }
}

private fun Exception.searchError(): SearchError = (this as? SearchException)?.error ?: SearchError.UNKNOWN
