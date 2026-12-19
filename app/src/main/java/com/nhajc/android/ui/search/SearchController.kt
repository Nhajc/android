package com.nhajc.android.ui.search

import com.nhajc.android.data.model.ItemType
import com.nhajc.android.data.model.SearchError
import com.nhajc.android.data.model.SearchException
import com.nhajc.android.data.model.SearchItem
import com.nhajc.android.data.model.Song
import com.nhajc.android.data.model.category
import com.nhajc.android.data.repository.SearchRepository
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SearchController(
    private val repository: SearchRepository,
    private val scope: CoroutineScope,
    query: String = "",
    category: ItemType? = null,
    private val debounceMillis: Long = 350
) {
    private val mutableModel = MutableStateFlow(
        SearchUiState(query = query, category = category)
    )
    val model = mutableModel.asStateFlow()
    private var searchJob: Job? = null
    private val favoriteUpdates = mutableMapOf<Uuid, Instant?>()

    fun updateFavorite(songId: Uuid, favoritedAt: Instant?) {
        favoriteUpdates[songId] = favoritedAt
        val current = model.value
        mutableModel.value = current.copy(items = current.items.map { it.withUpdatedFavorite() })
    }

    private fun SearchItem.withUpdatedFavorite(): SearchItem {
        if (this !is Song || id !in favoriteUpdates) return this
        return copy(favoritedAt = favoriteUpdates[id])
    }

    fun updateQuery(query: String) {
        mutableModel.value = model.value.copy(query = query)
        search(debounceMillis)
    }

    fun selectCategory(category: ItemType?) {
        if (model.value.category == category) return
        mutableModel.value = model.value.copy(category = category)
        search(0)
    }

    fun submit() = search(0)

    fun retry() {
        if (model.value.items.isNotEmpty() && model.value.hasNext) loadMore() else submit()
    }

    private fun search(waitMillis: Long) {
        searchJob?.cancel()
        favoriteUpdates.clear()
        val snapshot = model.value
        val query = snapshot.query.trim()
        val valid = query.isNotEmpty() && query.length <= 100
        mutableModel.value = snapshot.copy(
            items = emptyList(),
            isLoading = valid,
            isLoadingMore = false,
            hasSearched = query.isNotEmpty(),
            page = 0,
            hasNext = false,
            error = if (query.length > 100) SearchError.INVALID_QUERY else null
        )
        if (!valid) return
        searchJob = scope.launch {
            try {
                delay(waitMillis)
                val result = repository.search(query, snapshot.category)
                currentCoroutineContext().ensureActive()
                mutableModel.value = model.value.copy(
                    items = result.content.map { it.withUpdatedFavorite() },
                    hasNext = result.hasNext,
                    isLoading = false,
                    error = null
                )
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                currentCoroutineContext().ensureActive()
                mutableModel.value = model.value.copy(isLoading = false, error = exception.searchError())
            }
        }
    }

    fun loadMore() {
        val snapshot = model.value
        if (snapshot.isLoading || snapshot.isLoadingMore || !snapshot.hasNext) return
        mutableModel.value = snapshot.copy(isLoadingMore = true, error = null)
        searchJob = scope.launch {
            try {
                val page = snapshot.page + 1
                val result = repository.search(snapshot.query.trim(), snapshot.category, page)
                currentCoroutineContext().ensureActive()
                mutableModel.value = model.value.copy(
                    items = (model.value.items + result.content.map { it.withUpdatedFavorite() })
                        .distinctBy { it.category to it.id },
                    page = page,
                    hasNext = result.hasNext,
                    isLoadingMore = false,
                    error = null
                )
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                currentCoroutineContext().ensureActive()
                mutableModel.value = model.value.copy(isLoadingMore = false, error = exception.searchError())
            }
        }
    }
}

private fun Exception.searchError(): SearchError = (this as? SearchException)?.error ?: SearchError.UNKNOWN
