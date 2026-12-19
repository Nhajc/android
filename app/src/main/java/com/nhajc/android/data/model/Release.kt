package com.nhajc.android.data.model

import kotlin.uuid.Uuid
import kotlinx.datetime.LocalDate

data class Release(
    override val id: Uuid,
    override val title: String,
    val releaseType: ReleaseType,
    val releaseDate: LocalDate,
    val coverUrl: String?,
    val artists: List<ArtistSummary>,
    val songCount: Int,
    val isSaved: Boolean,
    val isDownloadSelected: Boolean = false
) : SearchItem {
    override val imageUrl: String? get() = coverUrl
}

enum class ReleaseType { ALBUM, SINGLE, EP, COMPILATION, UNKNOWN }

enum class ReleaseError {
    NOT_FOUND,
    SESSION_ENDED,
    NETWORK,
    INVALID_RESPONSE,
    SERVER
}

class ReleaseException(val error: ReleaseError, cause: Throwable? = null) : Exception(error.name, cause)
