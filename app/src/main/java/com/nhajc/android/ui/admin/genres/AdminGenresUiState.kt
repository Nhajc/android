package com.nhajc.android.ui.admin.genres

import com.nhajc.android.data.model.AdminError
import com.nhajc.android.data.model.AdminGenre

data class AdminGenresUiState(
    val query: String = "",
    val genres: List<AdminGenre> = emptyList(),
    val page: Int = -1,
    val hasNext: Boolean = false,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val saved: Boolean = false,
    val deletion: AdminGenre? = null,
    val error: AdminError? = null
)
