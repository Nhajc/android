package com.nhajc.android.data.repository

import com.nhajc.android.data.model.ItemType
import com.nhajc.android.data.model.SearchError
import com.nhajc.android.data.model.SearchException
import com.nhajc.android.data.model.SearchItem
import com.nhajc.android.data.model.Slice
import com.nhajc.android.data.network.SearchApi
import com.nhajc.android.data.network.model.ArtistSummaryResponse
import com.nhajc.android.data.network.model.PlaylistSummaryResponse
import com.nhajc.android.data.network.model.ReleaseSummaryResponse
import com.nhajc.android.data.network.model.SongResponse
import com.nhajc.android.data.network.model.TypedItemResponse
import com.nhajc.android.data.network.model.UnknownItem
import com.nhajc.android.data.network.networkCall
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SearchRepository @Inject constructor(private val api: SearchApi) {
    suspend fun search(query: String, category: ItemType? = null, page: Int = 0, size: Int = 20): Slice<SearchItem> =
        call {
            val keyword = validateSearch(query, page, size)
            val response: Slice<out TypedItemResponse> = when (category) {
                null -> api.search(keyword, page, size)
                ItemType.SONG -> api.searchSongs(keyword, page, size)
                ItemType.RELEASE -> api.searchReleases(keyword, page, size)
                ItemType.PLAYLIST -> api.searchPlaylists(keyword, page, size)
                ItemType.ARTIST -> api.searchArtists(keyword, page, size)
            }
            Slice(response.content.mapNotNull { it.toSearchItem() }, response.hasNext)
        }
}

private fun TypedItemResponse.toSearchItem(): SearchItem? = when (this) {
    is SongResponse -> asModel()
    is ReleaseSummaryResponse -> asModel()
    is PlaylistSummaryResponse -> asModel()
    is ArtistSummaryResponse -> asModel()
    UnknownItem -> null
}

private fun validateSearch(query: String, page: Int, size: Int): String {
    val trimmed = query.trim()
    if (trimmed.isEmpty() || trimmed.length > 100 || page < 0 || size !in 1..100) {
        throw SearchException(SearchError.INVALID_QUERY)
    }
    return trimmed
}

private suspend fun <T> call(block: suspend () -> T): T = networkCall(
    httpError = { error ->
        SearchException(
            when (error.code()) {
                401, 403 -> SearchError.SESSION_ENDED
                400 -> SearchError.INVALID_QUERY
                else -> SearchError.SERVER
            },
            error
        )
    },
    networkError = { SearchException(SearchError.NETWORK, it) },
    serializationError = { SearchException(SearchError.INVALID_RESPONSE, it) },
    block = block
)
