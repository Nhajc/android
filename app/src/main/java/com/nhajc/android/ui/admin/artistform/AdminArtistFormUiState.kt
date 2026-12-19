package com.nhajc.android.ui.admin.artistform

import com.nhajc.android.data.model.AdminError
import com.nhajc.android.data.model.ArtistDraft
import kotlin.uuid.Uuid

data class AdminArtistFormUiState(
    val editing: Boolean = false,
    val currentImageUrl: String? = null,
    val draft: ArtistDraft = ArtistDraft(),
    val busy: Boolean = false,
    val error: AdminError? = null,
    val savedId: Uuid? = null
)
