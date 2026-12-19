package com.nhajc.android.data.model

import android.net.Uri
import kotlin.uuid.Uuid
import kotlinx.datetime.LocalDate

enum class AdminError {
    INVALID_INPUT,
    INVALID_DATE,
    ARTISTS_REQUIRED,
    TOO_MANY_SELECTIONS,
    GENRE_EXISTS,
    INVALID_IMAGE,
    INVALID_AUDIO,
    IMAGE_TOO_LARGE,
    AUDIO_TOO_LARGE,
    FILE_UNAVAILABLE,
    NETWORK,
    SESSION_ENDED,
    FORBIDDEN,
    NOT_FOUND,
    CONFLICT,
    TOO_LARGE,
    UNSUPPORTED_AUDIO,
    BUSY,
    UNAVAILABLE,
    INVALID_RESPONSE,
    SERVER,
    ORDER_CHANGED,
    ARTIST_IN_USE
}

class AdminException(val error: AdminError, cause: Throwable? = null) : Exception(error.name, cause)

data class AdminFile(val uri: Uri, val name: String, val size: Long?, val mimeType: String)

data class AdminGenre(val id: Uuid, val name: String)

data class AdminSong(
    val title: String,
    val trackNumber: Int,
    val durationSeconds: Int,
    val id: Uuid,
    val description: String? = null,
    val artists: List<ArtistSummary> = emptyList()
)

data class AdminReleaseDetail(val release: Release, val songs: List<AdminSong>, val genreIds: Set<Uuid> = emptySet())

data class ArtistDraft(val name: String = "", val image: AdminFile? = null)

data class ReleaseDraft(
    val title: String = "",
    val type: ReleaseType = ReleaseType.ALBUM,
    val date: String = "",
    val artists: List<ArtistSummary> = emptyList(),
    val genreIds: Set<Uuid> = emptySet(),
    val image: AdminFile? = null
)

enum class UploadStatus { WAITING, UPLOADING, PROCESSING, DONE, FAILED }

data class UploadQueueItem(
    val id: Uuid = Uuid.random(),
    val file: AdminFile,
    val title: String,
    val status: UploadStatus = UploadStatus.WAITING,
    val progress: Float? = null,
    val error: AdminError? = null,
    val uploadedId: Uuid? = null,
    val durationSeconds: Int? = null,
    val description: String = "",
    val artists: List<ArtistSummary> = emptyList()
)

object AdminValidation {
    fun name(value: String, max: Int = 255): AdminError? =
        if (value.trim().isEmpty() || value.trim().length > max) AdminError.INVALID_INPUT else null

    fun release(draft: ReleaseDraft): AdminError? {
        name(draft.title)?.let { return it }
        if (draft.type == ReleaseType.UNKNOWN) return AdminError.INVALID_INPUT
        try {
            LocalDate.parse(draft.date.trim())
        } catch (
            _: IllegalArgumentException
        ) {
            return AdminError.INVALID_DATE
        }
        if (draft.artists.isEmpty()) return AdminError.ARTISTS_REQUIRED
        if (draft.artists.size > 20 || draft.genreIds.size > 20) return AdminError.TOO_MANY_SELECTIONS
        return null
    }
}
