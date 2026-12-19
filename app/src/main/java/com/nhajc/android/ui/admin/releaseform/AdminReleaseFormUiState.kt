package com.nhajc.android.ui.admin.releaseform

import com.nhajc.android.data.model.AdminError
import com.nhajc.android.data.model.AdminGenre
import com.nhajc.android.data.model.ArtistSummary
import com.nhajc.android.data.model.ReleaseDraft
import kotlin.uuid.Uuid

data class AdminReleaseFormUiState(
    val editing: Boolean = false,
    val loadingRelease: Boolean = false,
    val currentCoverUrl: String? = null,
    val draft: ReleaseDraft = ReleaseDraft(),
    val genres: List<AdminGenre> = emptyList(),
    val genrePage: Int = -1,
    val moreGenres: Boolean = false,
    val loadingGenres: Boolean = false,
    val pickerQuery: String = "",
    val pickerArtists: List<ArtistSummary> = emptyList(),
    val pickerPage: Int = 0,
    val morePickerArtists: Boolean = false,
    val loadingPicker: Boolean = false,
    val busy: Boolean = false,
    val error: AdminError? = null,
    val savedId: Uuid? = null
)
