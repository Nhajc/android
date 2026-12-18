package com.nhajc.android.data.repository

import com.nhajc.android.data.model.ItemType
import com.nhajc.android.data.model.SearchError
import com.nhajc.android.data.model.SearchPageViewModel
import com.nhajc.android.data.network.networkCall

interface SearchRepository {
    suspend fun search(query: String, category: ItemType? = null, page: Int = 0, size: Int = 20): SearchPageViewModel
}

class SearchRepositoryException(val reason: SearchError, cause: Throwable? = null) : Exception(reason.name, cause)

internal fun validateSearch(query: String, page: Int, size: Int): String {
    val trimmed = query.trim()
    if (trimmed.isEmpty() || trimmed.length > 100 || page < 0 || size !in 1..100) {
        throw SearchRepositoryException(SearchError.INVALID_QUERY)
    }
    return trimmed
}

internal suspend fun <T> repositoryCall(block: suspend () -> T): T = networkCall(
    httpError = { error ->
        SearchRepositoryException(
            when (error.code()) {
                401, 403 -> SearchError.UNAUTHORIZED
                400 -> SearchError.INVALID_QUERY
                else -> SearchError.SERVER
            },
            error
        )
    },
    networkError = { SearchRepositoryException(SearchError.NETWORK, it) },
    serializationError = { SearchRepositoryException(SearchError.INVALID_RESPONSE, it) },
    block = block
)
