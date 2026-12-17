package com.nhajc.android.ui.playlist

import com.nhajc.android.data.model.AppError
import com.nhajc.android.data.model.Playlist
import com.nhajc.android.data.model.Song
import kotlin.uuid.Uuid

data class PlaylistUiState(
    val playlist: Playlist? = null,
    val songs: List<Song> = emptyList(),
    val downloadProgress: Map<Uuid, Float> = emptyMap(),
    val isOwned: Boolean = false,
    val isUpdatingSave: Boolean = false,
    val isDeleteOpen: Boolean = false,
    val isDeleting: Boolean = false,
    val isDeleted: Boolean = false,
    val isEditOpen: Boolean = false,
    val editTitle: String = "",
    val editIsPrivate: Boolean = false,
    val isSavingEdit: Boolean = false,
    val editError: AppError? = null,
    val editDraft: com.nhajc.android.data.model.PlaylistEdit? = null,
    val loadingEdit: Boolean = false,
    val copiedId: kotlin.uuid.Uuid? = null,
    val error: AppError? = null
) {
    val canDownload: Boolean
        get() = if (canRemoveDownload) {
            songs.any { !it.isDownloaded && it.id !in downloadProgress }
        } else {
            songs.isNotEmpty()
        }

    val canRemoveDownload: Boolean
        get() = playlist?.isDownloadSelected == true
}
