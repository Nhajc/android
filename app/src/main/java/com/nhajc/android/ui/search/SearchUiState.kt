package com.nhajc.android.ui.search

import com.nhajc.android.data.model.ItemType
import com.nhajc.android.data.model.LibraryError
import com.nhajc.android.data.model.SearchError
import com.nhajc.android.data.model.SearchItem
import kotlin.uuid.Uuid

data class SearchUiState(
    val query: String = "",
    val category: ItemType? = null,
    val items: List<SearchItem> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasSearched: Boolean = false,
    val page: Int = 0,
    val hasNext: Boolean = false,
    val error: SearchError? = null,
    val updatingFavorites: Set<Uuid> = emptySet(),
    val favoriteError: LibraryError? = null
)
