package com.nhajc.android.ui.home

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.nhajc.android.R
import com.nhajc.android.data.model.LibraryTab
import com.nhajc.android.ui.common.MediaGridItem
import com.nhajc.android.ui.common.MediaListItem
import com.nhajc.android.ui.common.UserAvatarButton
import com.nhajc.android.ui.library.message
import com.nhajc.android.ui.musicmap.VietnamMap
import com.nhajc.android.ui.musicmap.message
import com.nhajc.android.ui.theme.NhajcTheme
import kotlin.uuid.Uuid
import kotlinx.coroutines.awaitCancellation

@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenArtist: (Uuid) -> Unit,
    onOpenRelease: (Uuid) -> Unit,
    onOpenPlaylist: (Uuid) -> Unit,
    onOpenMusicMap: () -> Unit = {},
    onOpenMusicRegion: (String) -> Unit = { onOpenMusicMap() },
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(lifecycle, viewModel) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.refreshMusicMap()
            awaitCancellation()
        }
    }

    HomeScreen(
        uiState = uiState, onOpenSettings = onOpenSettings,
        onOpenSearch = onOpenSearch,
        onOpenLibrary = { tab -> viewModel.openLibrary(tab, onOpenLibrary) },
        onOpenArtist = onOpenArtist, onOpenRelease = onOpenRelease,
        onOpenPlaylist = onOpenPlaylist,
        onOpenMusicMap = onOpenMusicMap,
        onOpenMusicRegion = onOpenMusicRegion,
        onPlayMapSong = viewModel::playMapSong,
        onRefreshMusicMap = viewModel::refreshMusicMap,
        onRefresh = viewModel::refresh, onPlayFavorite = viewModel::playFavorite
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    uiState: HomeUiState,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenSearch: () -> Unit = {},
    onOpenLibrary: (LibraryTab) -> Unit = {},
    onOpenArtist: (Uuid) -> Unit = {},
    onOpenRelease: (Uuid) -> Unit = {},
    onOpenPlaylist: (Uuid) -> Unit = {},
    onRefresh: () -> Unit = {},
    onPlayFavorite: (Uuid) -> Unit = {},
    onOpenMusicMap: () -> Unit = {},
    onOpenMusicRegion: (String) -> Unit = { onOpenMusicMap() },
    onPlayMapSong: (Uuid) -> Unit = {},
    onRefreshMusicMap: () -> Unit = onRefresh
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.home),
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    UserAvatarButton(
                        avatarUrl = uiState.user?.avatarUrl,
                        onClick = onOpenSettings
                    )
                },
                actions = {
                    IconButton(onClick = onRefresh, enabled = !uiState.isRefreshing) {
                        Icon(Icons.Outlined.Refresh, stringResource(R.string.home_refresh))
                    }
                }
            )
        }
    ) { innerPadding ->
        HomeFeed(
            uiState = uiState,
            onOpenSearch = onOpenSearch,
            onOpenLibrary = onOpenLibrary,
            onOpenArtist = onOpenArtist,
            onOpenRelease = onOpenRelease,
            onOpenPlaylist = onOpenPlaylist,
            onRefresh = onRefresh,
            onPlayFavorite = onPlayFavorite,
            onOpenMusicMap = onOpenMusicMap,
            onOpenMusicRegion = onOpenMusicRegion,
            onPlayMapSong = onPlayMapSong,
            onRefreshMusicMap = onRefreshMusicMap,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeFeed(
    uiState: HomeUiState,
    onOpenSearch: () -> Unit,
    onOpenLibrary: (LibraryTab) -> Unit,
    onOpenArtist: (Uuid) -> Unit,
    onOpenRelease: (Uuid) -> Unit,
    onOpenPlaylist: (Uuid) -> Unit,
    onRefresh: () -> Unit,
    onPlayFavorite: (Uuid) -> Unit,
    modifier: Modifier = Modifier,
    onOpenMusicMap: () -> Unit = {},
    onOpenMusicRegion: (String) -> Unit = { onOpenMusicMap() },
    onPlayMapSong: (Uuid) -> Unit = {},
    onRefreshMusicMap: () -> Unit = onRefresh
) {
    PullToRefreshBox(isRefreshing = uiState.isRefreshing, onRefresh = onRefresh, modifier = modifier) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("home-feed"),
            contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            item(key = "welcome") {
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        text = uiState.user?.username?.let { stringResource(R.string.home_greeting, it) }
                            ?: stringResource(R.string.home_welcome),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            item(key = "discovery") {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Outlined.Headphones, null, Modifier.size(36.dp))
                            Text(
                                stringResource(R.string.home_hero_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                stringResource(R.string.home_hero_description),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onOpenSearch, modifier = Modifier.testTag("home-open-search")) {
                                    Icon(Icons.Outlined.Search, null, Modifier.size(18.dp))
                                    Text(stringResource(R.string.search), Modifier.padding(start = 6.dp))
                                }
                                OutlinedButton(onClick = { onOpenLibrary(LibraryTab.RELEASES) }) {
                                    Text(stringResource(R.string.library))
                                }
                            }
                        }
                    }
                }
            }
            if (uiState.error != null) {
                item(key = "error") {
                    Card(
                        modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth().testTag("home-error"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.CloudOff, null)
                            Text(stringResource(uiState.error.message()))
                            if (!uiState.content.isEmpty) {
                                Text(
                                    stringResource(R.string.home_cached_content),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            TextButton(onClick = onRefresh, enabled = !uiState.isRefreshing) {
                                Text(stringResource(R.string.search_retry))
                            }
                        }
                    }
                }
            }
            if (uiState.isRefreshing && uiState.content.isEmpty) {
                item(key = "loading") {
                    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(stringResource(R.string.home_loading), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (uiState.content.isEmpty && !uiState.isRefreshing && uiState.error == null) {
                item(key = "empty") {
                    Column(
                        Modifier.padding(horizontal = 24.dp).testTag("home-empty"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(stringResource(R.string.home_empty_title), style = MaterialTheme.typography.titleLarge)
                        Text(
                            stringResource(R.string.home_empty_description),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (uiState.content.releases.isNotEmpty()) {
                item(key = "releases") {
                    HomeShelf(
                        R.string.home_saved_releases,
                        LibraryTab.RELEASES,
                        uiState.content.releases,
                        key = { it.id.toString() },
                        onOpenLibrary = onOpenLibrary
                    ) { release ->
                        MediaGridItem(
                            title = release.title,
                            subtitle = release.artists.joinToString(", ") { it.name },
                            imageUrl = release.coverUrl,
                            fallbackIcon = Icons.Outlined.Album,
                            showText = true,
                            onClick = { onOpenRelease(release.id) },
                            modifier = Modifier.width(152.dp)
                        )
                    }
                }
            }
            if (uiState.content.playlists.isNotEmpty()) {
                item(key = "playlists") {
                    HomeShelf(
                        R.string.home_playlists,
                        LibraryTab.PLAYLISTS,
                        uiState.content.playlists,
                        key = { it.id.toString() },
                        onOpenLibrary = onOpenLibrary
                    ) { playlist ->
                        MediaGridItem(
                            title = playlist.title,
                            subtitle = playlist.owner.username,
                            imageUrl = playlist.coverUrl,
                            fallbackIcon = Icons.AutoMirrored.Outlined.QueueMusic,
                            showText = true,
                            onClick = { onOpenPlaylist(playlist.id) },
                            modifier = Modifier.width(152.dp)
                        )
                    }
                }
            }
            item(key = "music-map") {
                HomeMusicMapCard(
                    uiState.musicMap,
                    onOpenMusicMap,
                    onOpenMusicRegion,
                    onPlayMapSong,
                    onRefreshMusicMap,
                    Modifier.padding(horizontal = 20.dp)
                )
            }
            if (uiState.content.artists.isNotEmpty()) {
                item(key = "artists") {
                    HomeShelf(
                        R.string.home_followed_artists,
                        LibraryTab.ARTISTS,
                        uiState.content.artists,
                        key = { it.id.toString() },
                        onOpenLibrary = onOpenLibrary
                    ) { artist ->
                        MediaGridItem(
                            title = artist.name,
                            subtitle = null,
                            imageUrl = artist.avatarUrl,
                            fallbackIcon = Icons.Outlined.Person,
                            showText = true,
                            isRound = true,
                            onClick = { onOpenArtist(artist.id) },
                            modifier = Modifier.width(128.dp)
                        )
                    }
                }
            }
            if (uiState.content.favorites.isNotEmpty()) {
                item(key = "favorites-title") {
                    HomeSectionTitle(R.string.home_favorites) { onOpenLibrary(LibraryTab.FAVORITES) }
                }
                items(uiState.content.favorites, key = { "favorite:${it.id}" }) { song ->
                    MediaListItem(
                        title = song.title,
                        subtitle = song.artists.joinToString(", ") { it.name },
                        imageUrl = song.coverUrl,
                        fallbackIcon = Icons.Outlined.MusicNote,
                        onClick = { onPlayFavorite(song.id) },
                        modifier = Modifier.testTag("home-play:${song.id}")
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeSectionTitle(@StringRes title: Int, onSeeAll: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(title),
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        TextButton(onClick = onSeeAll) { Text(stringResource(R.string.home_see_all)) }
    }
}

@Composable
private fun <T> HomeShelf(
    @StringRes title: Int,
    tab: LibraryTab,
    items: List<T>,
    key: (T) -> String,
    onOpenLibrary: (LibraryTab) -> Unit,
    card: @Composable (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HomeSectionTitle(title) { onOpenLibrary(tab) }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(items, key = key) { card(it) }
        }
    }
}

@Composable
private fun HomeMusicMapCard(
    state: HomeMusicMapState,
    onOpenMap: () -> Unit,
    onOpenRegion: (String) -> Unit,
    onPlaySong: (Uuid) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(modifier.fillMaxWidth().testTag("home-music-map-preview")) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.music_map_title),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = onOpenMap, modifier = Modifier.testTag("home-music-map")) {
                        Text(stringResource(R.string.home_music_map_explore))
                    }
                }
                Text(stringResource(R.string.home_music_map_summary), style = MaterialTheme.typography.bodySmall)
            }
            if (state.regions.isNotEmpty()) {
                VietnamMap(
                    state.regions,
                    state.overview?.regions.orEmpty(),
                    "VN",
                    onOpenRegion,
                    Modifier.fillMaxWidth().height(240.dp).testTag("home-music-map-canvas"),
                    interactive = false
                )
            }
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            Column(
                Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(stringResource(R.string.home_music_map_hint), style = MaterialTheme.typography.bodySmall)
                if (state.overview?.stale == true) {
                    Text(stringResource(R.string.music_map_stale), style = MaterialTheme.typography.labelSmall)
                }
                if (state.error != null) {
                    Text(
                        stringResource(state.error.message()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = onRetry, enabled = !state.loading) {
                        Text(stringResource(R.string.try_again))
                    }
                } else if (!state.loading && state.songs.isEmpty()) {
                    Text(
                        stringResource(R.string.home_music_map_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            state.songs.forEach { song ->
                MediaListItem(
                    title = song.title,
                    subtitle = song.artists.joinToString(", ") { it.name },
                    imageUrl = song.coverUrl,
                    fallbackIcon = Icons.Outlined.MusicNote,
                    onClick = { onPlaySong(song.id) },
                    modifier = Modifier.testTag("home-map-play:${song.id}")
                )
            }
        }
    }
}

@Preview(name = "Home Light", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Home Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeScreenPreview() {
    NhajcTheme(darkTheme = isSystemInDarkTheme()) {
        HomeScreen(uiState = HomeUiState(), onOpenSettings = {})
    }
}
