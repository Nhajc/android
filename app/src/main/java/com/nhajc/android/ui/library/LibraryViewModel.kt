package com.nhajc.android.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import com.nhajc.android.data.model.ArtistSummary
import com.nhajc.android.data.model.LibraryException
import com.nhajc.android.data.model.LibrarySort
import com.nhajc.android.data.model.LibraryTab
import com.nhajc.android.data.model.LibraryView
import com.nhajc.android.data.model.Playlist
import com.nhajc.android.data.model.PlaylistException
import com.nhajc.android.data.model.Release
import com.nhajc.android.data.model.Song
import com.nhajc.android.data.repository.DownloadRepository
import com.nhajc.android.data.repository.LibraryRepository
import com.nhajc.android.data.repository.PlaylistRepository
import com.nhajc.android.data.repository.UserRepository
import com.nhajc.android.playback.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val playlistRepository: PlaylistRepository,
    private val playbackController: PlaybackController,
    downloadRepository: DownloadRepository,
    userRepository: UserRepository
) : ViewModel() {
    private val state = MutableStateFlow(LibraryUiState())

    private val settings = libraryRepository.librarySettings

    private val query = state.map { it.query }.distinctUntilChanged()

    val uiState: StateFlow<LibraryUiState> = combine(
        state,
        settings,
        userRepository.user,
        downloadRepository.progress
    ) { current, settings, user, downloadProgress ->
        current.copy(settings = settings, user = user, downloadProgress = downloadProgress)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    private fun sortFor(tab: LibraryTab) = settings.filter { it.tab == tab }.map { it.sort }.distinctUntilChanged()

    val releases: Flow<PagingData<Release>> =
        combine(query, sortFor(LibraryTab.RELEASES), ::Pair)
            .flatMapLatest { (query, sort) -> libraryRepository.releases(query, sort) }

    val playlists: Flow<PagingData<Playlist>> =
        combine(query, sortFor(LibraryTab.PLAYLISTS), ::Pair)
            .flatMapLatest { (query, sort) -> libraryRepository.playlists(query, sort) }

    val artists: Flow<PagingData<ArtistSummary>> =
        combine(query, sortFor(LibraryTab.ARTISTS), ::Pair)
            .flatMapLatest { (query, sort) -> libraryRepository.artists(query, sort) }

    val favorites: Flow<PagingData<Song>> =
        combine(query, sortFor(LibraryTab.FAVORITES), ::Pair)
            .flatMapLatest { (query, sort) -> libraryRepository.songs(query, sort) }

    val downloads: Flow<PagingData<Song>> =
        combine(query, sortFor(LibraryTab.DOWNLOADS), ::Pair)
            .flatMapLatest { (query, sort) -> libraryRepository.downloads(query, sort) }

    fun onFavoriteClick(index: Int) {
        val current = uiState.value

        viewModelScope.launch {
            val songs = libraryRepository.favoriteList(current.query, current.settings.sort)

            playbackController.play(songs, index)
        }
    }

    fun onDownloadClick(index: Int) {
        val current = uiState.value

        viewModelScope.launch {
            val songs = libraryRepository.downloadList(current.query, current.settings.sort)

            playbackController.play(songs, index)
        }
    }

    fun onToggleFavorite(song: Song) {
        viewModelScope.launch {
            try {
                libraryRepository.setFavorite(song, !song.isFavorited)
            } catch (exception: LibraryException) {
                state.update { it.copy(error = exception.error) }
            }
        }
    }

    fun onTabSelect(tab: LibraryTab) {
        viewModelScope.launch { libraryRepository.setLibraryTab(tab) }
    }

    fun onSortChange(sort: LibrarySort) {
        val tab = uiState.value.settings.tab
        viewModelScope.launch { libraryRepository.setLibrarySort(tab, sort) }
    }

    fun onViewChange() {
        val views = LibraryView.entries
        val settings = uiState.value.settings
        val next = views[(settings.view.ordinal + 1) % views.size]

        viewModelScope.launch { libraryRepository.setLibraryView(settings.tab, next) }
    }

    fun onSearchOpen() {
        state.update { it.copy(isSearching = true) }
    }

    fun onSearchClose() {
        state.update { it.copy(isSearching = false, query = "") }
    }

    fun onQueryChange(query: String) {
        state.update { it.copy(query = query) }
    }

    fun onRefresh() {
        if (state.value.isRefreshing) {
            return
        }

        state.update { it.copy(isRefreshing = true, error = null) }

        viewModelScope.launch {
            try {
                libraryRepository.sync()
            } catch (exception: LibraryException) {
                state.update { it.copy(error = exception.error) }
            } finally {
                state.update { it.copy(isRefreshing = false) }
            }
        }
    }

    fun onErrorShown() {
        state.update { it.copy(error = null) }
    }

    fun onNewPlaylistOpen() {
        state.update { it.copy(isNewPlaylistOpen = true, newPlaylistError = null) }
    }

    fun onNewPlaylistDismiss() {
        if (state.value.isCreatingPlaylist) {
            return
        }

        state.update { it.copy(isNewPlaylistOpen = false) }
    }

    fun onCreatePlaylist(title: String) {
        if (state.value.isCreatingPlaylist) {
            return
        }

        state.update { it.copy(isCreatingPlaylist = true, newPlaylistError = null) }

        viewModelScope.launch {
            try {
                playlistRepository.create(title)
                state.update { it.copy(isNewPlaylistOpen = false) }
            } catch (exception: PlaylistException) {
                state.update { it.copy(newPlaylistError = exception.error) }
            } finally {
                state.update { it.copy(isCreatingPlaylist = false) }
            }
        }
    }
}
