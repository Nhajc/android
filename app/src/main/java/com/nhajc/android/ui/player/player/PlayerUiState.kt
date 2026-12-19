package com.nhajc.android.ui.player.player

import com.nhajc.android.data.model.LibraryError
import com.nhajc.android.data.model.Song

data class PlayerUiState(
    val song: Song? = null,
    val downloadProgress: Float? = null,
    val isUpdatingFavorite: Boolean = false,
    val error: LibraryError? = null
)
