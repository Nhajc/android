package com.nhajc.android.ui.playlist.addtoplaylist

import com.nhajc.android.data.model.Playlist
import com.nhajc.android.data.model.PlaylistError

data class AddToPlaylistUiState(
    val playlists: List<Playlist> = emptyList(),
    val isNewPlaylistOpen: Boolean = false,
    val isWorking: Boolean = false,
    val error: PlaylistError? = null,
    val addedTo: String? = null
)
