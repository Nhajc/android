package com.nhajc.android.ui.admin.artist

import com.nhajc.android.data.model.AdminError
import com.nhajc.android.data.model.Artist

data class AdminArtistUiState(
    val artist: Artist? = null,
    val loading: Boolean = true,
    val busy: Boolean = false,
    val saved: Boolean = false,
    val confirmDelete: Boolean = false,
    val deleted: Boolean = false,
    val error: AdminError? = null
)
