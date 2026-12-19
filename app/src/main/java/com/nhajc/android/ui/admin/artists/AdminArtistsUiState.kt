package com.nhajc.android.ui.admin.artists

import com.nhajc.android.data.model.AdminError
import com.nhajc.android.data.model.ArtistSummary

data class AdminArtistsUiState(
    val query: String = "",
    val artists: List<ArtistSummary> = emptyList(),
    val page: Int = 0,
    val hasNext: Boolean = false,
    val loading: Boolean = false,
    val error: AdminError? = null
)
