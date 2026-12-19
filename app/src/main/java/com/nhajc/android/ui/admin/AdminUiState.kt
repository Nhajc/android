package com.nhajc.android.ui.admin

import com.nhajc.android.data.model.AdminError
import com.nhajc.android.data.model.AdminGenre
import com.nhajc.android.data.model.AdminReleaseDetail
import com.nhajc.android.data.model.AdminSong
import com.nhajc.android.data.model.Artist
import com.nhajc.android.data.model.ArtistDraft
import com.nhajc.android.data.model.ArtistSummary
import com.nhajc.android.data.model.Release
import com.nhajc.android.data.model.ReleaseDraft
import com.nhajc.android.data.model.UploadQueueItem
import kotlin.uuid.Uuid

enum class AdminPage {
    HOME,
    ARTISTS,
    ARTIST,
    GENRES,
    RELEASES,
    NEW_ARTIST,
    NEW_GENRE,
    NEW_RELEASE,
    RELEASE,
    BATCH_UPLOAD,
    REVIEW_UPLOADS
}

data class CatalogDeletion(val kind: String, val id: Uuid, val title: String)

data class AdminUiState(
    val editingArtist: Uuid? = null,
    val editingRelease: Uuid? = null,
    val editingGenre: Uuid? = null,
    val editingSong: AdminSong? = null,
    val songTitle: String = "",
    val songDescription: String = "",
    val songArtists: List<ArtistSummary> = emptyList(),
    val deletion: CatalogDeletion? = null,
    val genreQuery: String = "",
    val checkingAccess: Boolean = true,
    val isAdmin: Boolean = false,
    val page: AdminPage = AdminPage.HOME,
    val query: String = "",
    val artists: List<ArtistSummary> = emptyList(),
    val releases: List<Release> = emptyList(),
    val listPage: Int = 0,
    val hasNext: Boolean = false,
    val loading: Boolean = false,
    val genres: List<AdminGenre> = emptyList(),
    val genrePage: Int = -1,
    val moreGenres: Boolean = false,
    val loadingGenres: Boolean = false,
    val pickerQuery: String = "",
    val pickerArtists: List<ArtistSummary> = emptyList(),
    val pickerPage: Int = 0,
    val morePickerArtists: Boolean = false,
    val loadingPicker: Boolean = false,
    val artist: Artist? = null,
    val release: AdminReleaseDetail? = null,
    val artistDraft: ArtistDraft = ArtistDraft(),
    val genreName: String = "",
    val releaseDraft: ReleaseDraft = ReleaseDraft(),
    val busy: Boolean = false,
    val error: AdminError? = null,
    val saved: Boolean = false,
    val uploadQueue: List<UploadQueueItem> = emptyList(),
    val songOrder: List<Uuid>? = null,
    val reviewOrder: List<Uuid> = emptyList(),
    val editingUpload: Uuid? = null,
    val confirmDiscard: Boolean = false
)
