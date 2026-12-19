package com.nhajc.android.data.model

import kotlin.uuid.Uuid

data class ArtistSummary(override val id: Uuid, val name: String, val avatarUrl: String?) : SearchItem {
    override val title: String get() = name
    override val imageUrl: String? get() = avatarUrl
}

data class Artist(
    val id: Uuid,
    val name: String,
    val avatarUrl: String?,
    val isFollowed: Boolean,
    val releases: List<Release>
)

enum class ArtistError {
    NETWORK,
    SESSION_ENDED,
    NOT_FOUND,
    FORBIDDEN,
    INVALID_RESPONSE,
    SERVER
}

class ArtistException(val error: ArtistError, cause: Throwable? = null) : Exception(error.name, cause)
