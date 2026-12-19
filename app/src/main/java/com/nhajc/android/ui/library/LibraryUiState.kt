package com.nhajc.android.ui.library

import com.nhajc.android.data.model.LibraryError
import com.nhajc.android.data.model.LibrarySettings
import com.nhajc.android.data.model.PlaylistError
import com.nhajc.android.data.model.User
import kotlin.uuid.Uuid

data class LibraryUiState(
    val user: User? = null,
    val settings: LibrarySettings = LibrarySettings(),
    val query: String = "",
    val isSearching: Boolean = false,
    val isRefreshing: Boolean = false,
    val downloadProgress: Map<Uuid, Float> = emptyMap(),
    val error: LibraryError? = null,
    val isNewPlaylistOpen: Boolean = false,
    val isCreatingPlaylist: Boolean = false,
    val newPlaylistError: PlaylistError? = null
)
