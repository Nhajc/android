package com.nhajc.android.ui.library

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import com.nhajc.android.R
import com.nhajc.android.data.model.ArtistSummary
import com.nhajc.android.data.model.LibraryError
import com.nhajc.android.data.model.LibrarySettings
import com.nhajc.android.data.model.LibrarySort
import com.nhajc.android.data.model.LibraryTab
import com.nhajc.android.data.model.Playlist
import com.nhajc.android.data.model.Release
import com.nhajc.android.data.model.ReleaseType
import com.nhajc.android.data.model.Song
import com.nhajc.android.ui.common.MediaEntry
import com.nhajc.android.ui.common.PagedMediaItems
import com.nhajc.android.ui.common.SearchTopBar
import com.nhajc.android.ui.common.SongMenuButton
import com.nhajc.android.ui.common.SortButton
import com.nhajc.android.ui.common.UserAvatarButton
import com.nhajc.android.ui.common.ViewStyleButton
import com.nhajc.android.ui.common.label
import com.nhajc.android.ui.playlist.addtoplaylist.AddToPlaylistScreen
import com.nhajc.android.ui.playlist.playlist.NewPlaylistDialog
import com.nhajc.android.ui.theme.NhajcTheme
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.datetime.LocalDate

@Composable
fun LibraryScreen(
    onOpenSettings: () -> Unit,
    onOpenArtist: (Uuid) -> Unit,
    onOpenRelease: (Uuid) -> Unit,
    onOpenPlaylist: (Uuid) -> Unit,
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LibraryScreen(
        uiState = uiState,
        releases = viewModel.releases,
        playlists = viewModel.playlists,
        artists = viewModel.artists,
        favorites = viewModel.favorites,
        downloads = viewModel.downloads,
        onTabSelect = viewModel::onTabSelect,
        onSortChange = viewModel::onSortChange,
        onViewChange = viewModel::onViewChange,
        onSearchOpen = viewModel::onSearchOpen,
        onSearchClose = viewModel::onSearchClose,
        onQueryChange = viewModel::onQueryChange,
        onRefresh = viewModel::onRefresh,
        onErrorShown = viewModel::onErrorShown,
        onNewPlaylistOpen = viewModel::onNewPlaylistOpen,
        onNewPlaylistDismiss = viewModel::onNewPlaylistDismiss,
        onCreatePlaylist = viewModel::onCreatePlaylist,
        onFavoriteClick = viewModel::onFavoriteClick,
        onDownloadClick = viewModel::onDownloadClick,
        onToggleFavorite = viewModel::onToggleFavorite,
        onOpenSettings = onOpenSettings,
        onOpenArtist = onOpenArtist,
        onOpenRelease = onOpenRelease,
        onOpenPlaylist = onOpenPlaylist
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryScreen(
    uiState: LibraryUiState,
    releases: Flow<PagingData<Release>>,
    playlists: Flow<PagingData<Playlist>>,
    artists: Flow<PagingData<ArtistSummary>>,
    favorites: Flow<PagingData<Song>>,
    downloads: Flow<PagingData<Song>>,
    onTabSelect: (LibraryTab) -> Unit,
    onSortChange: (LibrarySort) -> Unit,
    onViewChange: () -> Unit,
    onSearchOpen: () -> Unit,
    onSearchClose: () -> Unit,
    onQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onErrorShown: () -> Unit,
    onNewPlaylistOpen: () -> Unit,
    onNewPlaylistDismiss: () -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onFavoriteClick: (index: Int) -> Unit,
    onDownloadClick: (index: Int) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenArtist: (Uuid) -> Unit,
    onOpenRelease: (Uuid) -> Unit,
    onOpenPlaylist: (Uuid) -> Unit,
    modifier: Modifier = Modifier,
    onToggleFavorite: (Song) -> Unit = {}
) {
    val settings = uiState.settings
    val snackbarHostState = remember { SnackbarHostState() }
    var songToAdd by remember { mutableStateOf<Song?>(null) }
    val errorMessage = uiState.error?.let { stringResource(it.message()) }

    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            snackbarHostState.showSnackbar(errorMessage)
            onErrorShown()
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            SearchTopBar(
                title = stringResource(R.string.library),
                placeholder = stringResource(R.string.find_in_library),
                query = uiState.query,
                isSearching = uiState.isSearching,
                onQueryChange = onQueryChange,
                onSearchOpen = onSearchOpen,
                onSearchClose = onSearchClose,
                navigationIcon = {
                    UserAvatarButton(
                        avatarUrl = uiState.user?.avatarUrl,
                        onClick = onOpenSettings
                    )
                },
                actions = {
                    IconButton(onClick = onNewPlaylistOpen) {
                        Icon(
                            Icons.Outlined.Add,
                            contentDescription = stringResource(R.string.new_playlist)
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            LibraryTabs(selected = settings.tab, onTabSelect = onTabSelect)

            LibraryToolbar(
                settings = settings,
                onSortChange = onSortChange,
                onViewChange = onViewChange
            )

            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                LibraryContent(
                    uiState = uiState,
                    releases = releases,
                    playlists = playlists,
                    artists = artists,
                    favorites = favorites,
                    downloads = downloads,
                    onFavoriteClick = onFavoriteClick,
                    onDownloadClick = onDownloadClick,
                    onToggleFavorite = onToggleFavorite,
                    onAddToPlaylist = { songToAdd = it },
                    onOpenRelease = onOpenRelease,
                    onOpenPlaylist = onOpenPlaylist,
                    onOpenArtist = onOpenArtist
                )
            }
        }
    }

    AddToPlaylistScreen(songToAdd, snackbarHostState) { songToAdd = null }

    if (uiState.isNewPlaylistOpen) {
        NewPlaylistDialog(
            isCreating = uiState.isCreatingPlaylist,
            error = uiState.newPlaylistError,
            onCreate = onCreatePlaylist,
            onDismiss = onNewPlaylistDismiss
        )
    }
}

@Composable
private fun LibraryTabs(selected: LibraryTab, onTabSelect: (LibraryTab) -> Unit) {
    val state = rememberLazyListState()

    LaunchedEffect(selected) {
        val layout = state.layoutInfo
        val item = layout.visibleItemsInfo.find { it.index == selected.ordinal }
        if (item == null || item.offset < 0 || item.offset + item.size > layout.viewportEndOffset) {
            state.scrollToItem(selected.ordinal)
        }
    }

    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        state = state,
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        items(LibraryTab.entries) { tab ->
            FilterChip(
                selected = tab == selected,
                onClick = { onTabSelect(tab) },
                label = { Text(stringResource(tab.label())) }
            )
        }
    }
}

@Composable
private fun LibraryToolbar(settings: LibrarySettings, onSortChange: (LibrarySort) -> Unit, onViewChange: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SortButton(
            options = settings.tab.sortOptions,
            selected = settings.sort,
            isPlaylist = settings.tab == LibraryTab.PLAYLISTS,
            onSelect = onSortChange
        )

        ViewStyleButton(view = settings.view, onClick = onViewChange)
    }
}

@Composable
private fun LibraryContent(
    uiState: LibraryUiState,
    releases: Flow<PagingData<Release>>,
    playlists: Flow<PagingData<Playlist>>,
    artists: Flow<PagingData<ArtistSummary>>,
    favorites: Flow<PagingData<Song>>,
    downloads: Flow<PagingData<Song>>,
    onFavoriteClick: (index: Int) -> Unit,
    onDownloadClick: (index: Int) -> Unit,
    onToggleFavorite: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onOpenRelease: (Uuid) -> Unit,
    onOpenPlaylist: (Uuid) -> Unit,
    onOpenArtist: (Uuid) -> Unit
) {
    val view = uiState.settings.view
    val isFiltered = uiState.query.isNotBlank()
    val unavailable = stringResource(R.string.playlist_unavailable)

    when (uiState.settings.tab) {
        LibraryTab.RELEASES -> {
            val items = releases.collectAsLazyPagingItems()
            PagedMediaItems(
                items = items,
                view = view,
                emptyText = emptyText(isFiltered, R.string.empty_releases),
                key = { it.id.toString() },
                entry = { release -> release.entry() },
                onItemClick = { index -> items.peek(index)?.let { onOpenRelease(it.id) } }
            )
        }

        LibraryTab.PLAYLISTS -> {
            val items = playlists.collectAsLazyPagingItems()
            PagedMediaItems(
                items = items,
                view = view,
                emptyText = emptyText(isFiltered, R.string.empty_playlists),
                key = { it.id.toString() },
                entry = { playlist -> playlist.entry(unavailable) },
                onItemClick = { index -> items.peek(index)?.let { onOpenPlaylist(it.id) } }
            )
        }

        LibraryTab.ARTISTS -> {
            val items = artists.collectAsLazyPagingItems()
            PagedMediaItems(
                items = items,
                view = view,
                emptyText = emptyText(isFiltered, R.string.empty_artists),
                key = { it.id.toString() },
                entry = { artist -> artist.entry() },
                onItemClick = { index -> items.peek(index)?.let { onOpenArtist(it.id) } }
            )
        }

        LibraryTab.FAVORITES -> PagedMediaItems(
            items = favorites.collectAsLazyPagingItems(),
            view = view,
            emptyText = emptyText(isFiltered, R.string.empty_favorites),
            key = { it.id.toString() },
            entry = { song -> song.entry(uiState.downloadProgress[song.id]) },
            onItemClick = onFavoriteClick,
            itemActions = { song ->
                SongMenuButton(
                    isFavorite = song.isFavorited,
                    isFavoriteEnabled = true,
                    onFavoriteClick = { onToggleFavorite(song) },
                    onAddToPlaylistClick = { onAddToPlaylist(song) }
                )
            }
        )

        LibraryTab.DOWNLOADS -> PagedMediaItems(
            items = downloads.collectAsLazyPagingItems(),
            view = view,
            emptyText = emptyText(isFiltered, R.string.empty_downloads),
            key = { it.id.toString() },
            entry = { song -> song.entry(uiState.downloadProgress[song.id]) },
            onItemClick = onDownloadClick
        )
    }
}

@Composable
private fun Release.entry(): MediaEntry {
    val type = stringResource(releaseType.label())
    val artistNames = artists.joinToString(", ") { it.name }

    val subtitle = if (artistNames.isEmpty()) {
        type
    } else {
        "$type · $artistNames"
    }

    return MediaEntry(title, subtitle, coverUrl, Icons.Outlined.Album)
}

private fun Playlist.entry(unavailable: String) = MediaEntry(
    title,
    if (isRemoteRemoved) unavailable else owner.username,
    coverUrl,
    Icons.AutoMirrored.Outlined.QueueMusic
)

private fun ArtistSummary.entry() = MediaEntry(name, null, avatarUrl, Icons.Outlined.Person, isRound = true)

private fun Song.entry(downloadProgress: Float?) = MediaEntry(
    title = title,
    subtitle = artists.joinToString(", ") { it.name },
    imageUrl = coverUrl,
    fallbackIcon = Icons.Outlined.MusicNote,
    downloadProgress = downloadProgress
)

@Composable
private fun emptyText(isFiltered: Boolean, @StringRes empty: Int): String = if (isFiltered) {
    stringResource(R.string.no_results)
} else {
    stringResource(empty)
}

@StringRes
private fun LibraryTab.label(): Int = when (this) {
    LibraryTab.RELEASES -> R.string.releases
    LibraryTab.PLAYLISTS -> R.string.playlists
    LibraryTab.ARTISTS -> R.string.artists
    LibraryTab.FAVORITES -> R.string.favorites
    LibraryTab.DOWNLOADS -> R.string.downloads
}

@StringRes
fun LibraryError.message(): Int = when (this) {
    LibraryError.INVALID_INPUT -> R.string.error_invalid_input
    LibraryError.SESSION_ENDED -> R.string.error_session_ended
    LibraryError.NETWORK -> R.string.error_network
    LibraryError.INVALID_RESPONSE -> R.string.error_invalid_response
    LibraryError.SERVER -> R.string.error_server
}

@Preview(name = "Library Light", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Library Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LibraryScreenPreview() {
    val sampleReleases = listOf(
        Release(
            id = Uuid.random(),
            title = "First Light",
            songCount = 8,
            releaseType = ReleaseType.ALBUM,
            releaseDate = LocalDate(2026, 1, 1),
            coverUrl = null,
            artists = listOf(ArtistSummary(Uuid.random(), "Artist A", null)),
            isSaved = true
        ),
        Release(
            id = Uuid.random(),
            title = "Night Drive",
            songCount = 1,
            releaseType = ReleaseType.SINGLE,
            releaseDate = LocalDate(2026, 2, 1),
            coverUrl = null,
            artists = emptyList(),
            isSaved = true
        )
    )

    NhajcTheme(darkTheme = isSystemInDarkTheme()) {
        LibraryScreen(
            uiState = LibraryUiState(),
            releases = flowOf(PagingData.from(sampleReleases)),
            playlists = flowOf(PagingData.empty<Playlist>()),
            artists = flowOf(PagingData.empty<ArtistSummary>()),
            favorites = flowOf(PagingData.empty<Song>()),
            downloads = flowOf(PagingData.empty<Song>()),
            onTabSelect = {},
            onSortChange = {},
            onViewChange = {},
            onSearchOpen = {},
            onSearchClose = {},
            onQueryChange = {},
            onRefresh = {},
            onErrorShown = {},
            onNewPlaylistOpen = {},
            onNewPlaylistDismiss = {},
            onCreatePlaylist = {},
            onFavoriteClick = {},
            onDownloadClick = {},
            onOpenSettings = {},
            onOpenArtist = {},
            onOpenRelease = {},
            onOpenPlaylist = {}
        )
    }
}
