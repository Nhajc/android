package com.nhajc.android.ui.musicmap

import com.nhajc.android.data.model.MusicMapAssignmentCandidate
import com.nhajc.android.data.model.MusicMapDetail
import com.nhajc.android.data.model.MusicMapError
import com.nhajc.android.data.model.MusicMapOverview
import com.nhajc.android.data.model.MusicMapSettings
import com.nhajc.android.data.model.MusicRegion
import kotlin.uuid.Uuid

data class MusicMapUiState(
    val regions: List<MusicRegion> = emptyList(),
    val selected: String = "VN",
    val days: Int = 7,
    val listMode: Boolean = false,
    val query: String = "",
    val tab: Int = 0,
    val overview: MusicMapOverview? = null,
    val detail: MusicMapDetail? = null,
    val settings: MusicMapSettings? = null,
    val settingsOpen: Boolean = false,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val error: MusicMapError? = null,
    val isAdmin: Boolean = false,
    val candidateType: String = "artist",
    val candidateQuery: String = "",
    val candidates: List<MusicMapAssignmentCandidate> = emptyList(),
    val searching: Boolean = false,
    val editorArtist: MusicMapAssignmentCandidate? = null,
    val editorLink: Uuid? = null,
    val editorKind: String = "BASE",
    val editorNote: String = ""
)
