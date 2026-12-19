package com.nhajc.android.ui.home

import com.nhajc.android.data.model.HomeContent
import com.nhajc.android.data.model.LibraryError
import com.nhajc.android.data.model.MusicMapError
import com.nhajc.android.data.model.MusicMapOverview
import com.nhajc.android.data.model.MusicRegion
import com.nhajc.android.data.model.Song
import com.nhajc.android.data.model.User

data class HomeUiState(
    val user: User? = null,
    val content: HomeContent = HomeContent(),
    val isRefreshing: Boolean = false,
    val error: LibraryError? = null,
    val musicMap: HomeMusicMapState = HomeMusicMapState()
)

data class HomeMusicMapState(
    val regions: List<MusicRegion> = emptyList(),
    val overview: MusicMapOverview? = null,
    val songs: List<Song> = emptyList(),
    val loading: Boolean = false,
    val error: MusicMapError? = null
)
