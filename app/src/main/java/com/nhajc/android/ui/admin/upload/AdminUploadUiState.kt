package com.nhajc.android.ui.admin.upload

import com.nhajc.android.data.model.AdminError
import com.nhajc.android.data.model.AdminReleaseDetail
import com.nhajc.android.data.model.ArtistSummary
import com.nhajc.android.data.model.UploadQueueItem
import kotlin.uuid.Uuid

data class AdminUploadUiState(
    val release: AdminReleaseDetail? = null,
    val loading: Boolean = true,
    val queue: List<UploadQueueItem> = emptyList(),
    val reviewing: Boolean = false,
    val reviewOrder: List<Uuid> = emptyList(),
    val editingUpload: Uuid? = null,
    val pickerQuery: String = "",
    val pickerArtists: List<ArtistSummary> = emptyList(),
    val pickerPage: Int = 0,
    val morePickerArtists: Boolean = false,
    val loadingPicker: Boolean = false,
    val busy: Boolean = false,
    val error: AdminError? = null,
    val confirmDiscard: Boolean = false,
    val published: Boolean = false,
    val discarded: Boolean = false
) {
    /** Staged uploads exist on the server until they are published or discarded. */
    val hasStaged: Boolean get() = queue.any { it.uploadedId != null }
}
