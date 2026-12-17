package com.nhajc.android.ui.search

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nhajc.android.data.model.ItemType
import com.nhajc.android.data.model.Song
import com.nhajc.android.data.repository.SearchRepository
import com.nhajc.android.ui.common.message
import com.nhajc.android.ui.playlist.AddToPlaylistSheet
import kotlin.uuid.Uuid

@Composable
fun SearchRoute(
    repository: SearchRepository,
    onOpenArtist: (Uuid) -> Unit,
    onOpenRelease: (Uuid) -> Unit,
    onOpenPlaylist: (Uuid) -> Unit,
    playbackViewModel: SearchPlaybackViewModel = hiltViewModel()
) {
    var query by rememberSaveable { mutableStateOf("") }
    var categoryName by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val controller = remember(repository, scope) {
        SearchController(repository, scope, query, categoryName?.let(ItemType::valueOf))
    }
    val model by controller.model.collectAsStateWithLifecycle()
    val songActions by playbackViewModel.songActions.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var songToAdd by remember { mutableStateOf<Song?>(null) }

    val errorMessage = songActions.error?.let { stringResource(it.message()) }
    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            snackbar.showSnackbar(errorMessage)
            playbackViewModel.onErrorShown()
        }
    }
    LaunchedEffect(controller) { controller.submit() }

    SearchScreen(
        model = model,
        onQueryChange = {
            query = it
            controller.updateQuery(it)
        },
        onCategoryChange = {
            controller.selectCategory(it)
            categoryName = it?.name
        },
        onSubmit = controller::submit,
        onRetry = controller::retry,
        onLoadMore = controller::loadMore,
        onSongClick = { item ->
            val songs = model.items.mapNotNull { it.song }
            val index = songs.indexOfFirst { it.id == item.song?.id }

            if (index >= 0) {
                playbackViewModel.play(songs, index)
            }
        },
        onArtistClick = { item -> onOpenArtist(Uuid.parse(item.id)) },
        onReleaseClick = { item -> onOpenRelease(Uuid.parse(item.id)) },
        onPlaylistClick = { item -> onOpenPlaylist(Uuid.parse(item.id)) },
        songActions = songActions,
        onToggleFavorite = { song -> playbackViewModel.toggleFavorite(song, controller::updateFavorite) },
        onAddToPlaylist = { songToAdd = it },
        snackbarHostState = snackbar
    )
    AddToPlaylistSheet(songToAdd, snackbar) { songToAdd = null }
}
