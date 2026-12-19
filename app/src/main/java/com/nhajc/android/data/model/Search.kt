package com.nhajc.android.data.model

import kotlin.uuid.Uuid

enum class ItemType {
    RELEASE,
    PLAYLIST,
    SONG,
    ARTIST
}

enum class SearchError {
    NETWORK,
    SESSION_ENDED,
    INVALID_QUERY,
    INVALID_RESPONSE,
    SERVER,
    UNKNOWN
}

class SearchException(val error: SearchError, cause: Throwable? = null) : Exception(error.name, cause)

sealed interface SearchItem {
    val id: Uuid
    val title: String
    val imageUrl: String?
}

val SearchItem.category: ItemType
    get() = when (this) {
        is ArtistSummary -> ItemType.ARTIST
        is Release -> ItemType.RELEASE
        is Playlist -> ItemType.PLAYLIST
        is Song -> ItemType.SONG
    }
