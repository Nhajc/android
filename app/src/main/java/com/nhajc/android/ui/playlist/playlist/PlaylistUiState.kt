package com.nhajc.android.ui.playlist.playlist

import com.nhajc.android.data.model.LibraryError
import com.nhajc.android.data.model.Playlist
import com.nhajc.android.data.model.PlaylistEdit
import com.nhajc.android.data.model.PlaylistError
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
    val isSavingEdit: Boolean = false,
    val editError: PlaylistError? = null,
    val originalEdit: PlaylistEdit? = null,
    val editDraft: PlaylistEdit? = null,
    val loadingEdit: Boolean = false,
    val editNeedsReload: Boolean = false,
    val copiedId: kotlin.uuid.Uuid? = null,
    val favoriteError: LibraryError? = null,
    val error: PlaylistError? = null
) {
    val hasEditChanges: Boolean
        get() = editDraft != originalEdit

    val canSaveEdit: Boolean
        get() = isEditOpen && hasEditChanges && !loadingEdit && !isSavingEdit &&
            !editNeedsReload && (editDraft?.title?.trim()?.length ?: 0) in 1..255

    val canDownload: Boolean
        get() = if (canRemoveDownload) {
            songs.any { !it.isDownloaded && it.id !in downloadProgress }
        } else {
            songs.isNotEmpty()
        }

    val isDownloading: Boolean
        get() = songs.any { it.id in downloadProgress }

    val canRemoveDownload: Boolean
        get() = playlist?.isDownloadSelected == true
}
