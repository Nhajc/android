package com.nhajc.android.data.repository

import com.nhajc.android.data.model.ArtistSummary
import com.nhajc.android.data.model.ItemType
import com.nhajc.android.data.model.SearchItemViewModel
import com.nhajc.android.data.model.SearchPageViewModel
import com.nhajc.android.data.model.Song
import com.nhajc.android.data.network.SearchApi
import com.nhajc.android.data.network.model.ArtistSummaryResponse
import com.nhajc.android.data.network.model.PlaylistSummaryResponse
import com.nhajc.android.data.network.model.ReleaseSummaryResponse
import com.nhajc.android.data.network.model.Slice
import com.nhajc.android.data.network.model.SongResponse
import com.nhajc.android.data.network.model.TypedItemResponse
import com.nhajc.android.data.network.model.UnknownItem
import javax.inject.Inject

class ApiSearchRepository @Inject constructor(private val api: SearchApi) : SearchRepository {
    override suspend fun search(query: String, category: ItemType?, page: Int, size: Int): SearchPageViewModel =
        repositoryCall {
            val keyword = validateSearch(query, page, size)
            val response: Slice<out TypedItemResponse> = when (category) {
                null -> api.search(keyword, page, size)
                ItemType.SONG -> api.searchSongs(keyword, page, size)
                ItemType.RELEASE -> api.searchReleases(keyword, page, size)
                ItemType.PLAYLIST -> api.searchPlaylists(keyword, page, size)
                ItemType.ARTIST -> api.searchArtists(keyword, page, size)
            }
            SearchPageViewModel(response.content.mapNotNull { it.toViewModel() }, page, response.hasNext)
        }
}

private fun TypedItemResponse.toViewModel(): SearchItemViewModel? = when (this) {
    is SongResponse -> SearchItemViewModel(
        id = id.toString(),
        category = ItemType.SONG,
        title = title,
        imageUrl = coverUrl,
        artists = artists.map { it.name },
        releaseTitle = releaseTitle,
        durationSeconds = durationSeconds,
        song = Song(
            id = id, title = title, trackNumber = trackNumber, durationSeconds = durationSeconds,
            artists = artists.map { ArtistSummary(it.id, it.name, it.avatarUrl) },
            releaseId = releaseId, releaseTitle = releaseTitle, coverUrl = coverUrl,
            lastActivityAt = lastActivityAt,
            favoritedAt = favoritedAt
        )
    )

    is ReleaseSummaryResponse -> SearchItemViewModel(
        id = id.toString(),
        category = ItemType.RELEASE,
        title = title,
        imageUrl = coverUrl,
        artists = artists.map { it.name },
        songCount = songCount
    )

    is PlaylistSummaryResponse -> SearchItemViewModel(
        id = id.toString(),
        category = ItemType.PLAYLIST,
        title = title,
        imageUrl = coverUrl,
        ownerName = owner.username,
        songCount = songCount
    )

    is ArtistSummaryResponse -> SearchItemViewModel(
        id = id.toString(),
        category = ItemType.ARTIST,
        title = name,
        imageUrl = avatarUrl
    )

    UnknownItem -> null
}
