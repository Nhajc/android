package com.nhajc.android.ui.admin.releases

import com.nhajc.android.data.model.AdminError
import com.nhajc.android.data.model.Release

data class AdminReleasesUiState(
    val query: String = "",
    val releases: List<Release> = emptyList(),
    val page: Int = 0,
    val hasNext: Boolean = false,
    val loading: Boolean = false,
    val error: AdminError? = null
)
