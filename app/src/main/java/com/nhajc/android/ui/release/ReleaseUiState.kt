package com.nhajc.android.ui.release

import com.nhajc.android.data.model.LibraryError
import com.nhajc.android.data.model.Release
import com.nhajc.android.data.model.ReleaseError
import com.nhajc.android.data.model.Song
import kotlin.uuid.Uuid

data class ReleaseUiState(
    val release: Release? = null,
    val songs: List<Song> = emptyList(),
    val downloadProgress: Map<Uuid, Float> = emptyMap(),
    val isUpdatingSave: Boolean = false,
    val favoriteError: LibraryError? = null,
    val error: ReleaseError? = null
) {
    val canDownload: Boolean
        get() = if (canRemoveDownload) {
            songs.any { !it.isDownloaded && it.id !in downloadProgress }
        } else {
            songs.isNotEmpty()
        }

    val isDownloading: Boolean
        get() = songs.any { it.id in downloadProgress }

    val canRemoveDownload: Boolean
        get() = release?.isDownloadSelected == true
}
