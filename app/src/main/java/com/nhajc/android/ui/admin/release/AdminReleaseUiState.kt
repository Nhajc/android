package com.nhajc.android.ui.admin.release

import com.nhajc.android.data.model.AdminError
import com.nhajc.android.data.model.AdminReleaseDetail
import com.nhajc.android.data.model.AdminSong
import com.nhajc.android.data.model.ArtistSummary
import kotlin.uuid.Uuid

data class AdminReleaseUiState(
    val release: AdminReleaseDetail? = null,
    val loading: Boolean = true,
    val busy: Boolean = false,
    val saved: Boolean = false,
    val error: AdminError? = null,
    val songOrder: List<Uuid>? = null,
    val editingSong: AdminSong? = null,
    val songTitle: String = "",
    val songDescription: String = "",
    val songArtists: List<ArtistSummary> = emptyList(),
    val pickerQuery: String = "",
    val pickerArtists: List<ArtistSummary> = emptyList(),
    val pickerPage: Int = 0,
    val morePickerArtists: Boolean = false,
    val loadingPicker: Boolean = false,
    val confirmDeleteRelease: Boolean = false,
    val deletingSong: AdminSong? = null,
    val deleted: Boolean = false
)
