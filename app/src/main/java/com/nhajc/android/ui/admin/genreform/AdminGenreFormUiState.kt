package com.nhajc.android.ui.admin.genreform

import com.nhajc.android.data.model.AdminError

data class AdminGenreFormUiState(
    val editing: Boolean = false,
    val name: String = "",
    val busy: Boolean = false,
    val error: AdminError? = null,
    val saved: Boolean = false
)
