package com.nhajc.android.data.model

import android.net.Uri
import kotlin.time.Instant
import kotlin.uuid.Uuid

data class Playlist(
    override val id: Uuid,
    override val title: String,
    val coverUrl: String?,
    val isPrivate: Boolean,
    val owner: UserSummary,
    val isSaved: Boolean,
    val isRemoteRemoved: Boolean = false,
    val isDownloadSelected: Boolean = false,
    val songCount: Int? = null
) : SearchItem {
    override val imageUrl: String? get() = coverUrl
}

data class PlaylistEdit(
    val title: String,
    val isPrivate: Boolean,
    val coverUrl: String?,
    val songs: List<Song>,
    val updatedAt: Instant,
    val image: Uri? = null
)

enum class PlaylistError {
    INVALID_INPUT,
    INVALID_IMAGE,
    LIMIT_REACHED,
    FULL,
    SONGS_UNAVAILABLE,
    CONFLICT,
    FORBIDDEN,
    NOT_FOUND,
    SESSION_ENDED,
    NETWORK,
    INVALID_RESPONSE,
    SERVER
}

class PlaylistException(val error: PlaylistError, cause: Throwable? = null) : Exception(error.name, cause)
