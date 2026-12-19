package com.nhajc.android.ui.admin.release

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nhajc.android.R
import com.nhajc.android.data.model.AdminReleaseDetail
import com.nhajc.android.data.model.AdminSong
import com.nhajc.android.data.model.ArtistSummary
import com.nhajc.android.data.model.Release
import com.nhajc.android.data.model.ReleaseType
import com.nhajc.android.ui.admin.AdminDeleteDialog
import com.nhajc.android.ui.admin.AdminErrorMessage
import com.nhajc.android.ui.admin.AdminLoading
import com.nhajc.android.ui.admin.AdminSavedBanner
import com.nhajc.android.ui.admin.AdminScaffold
import com.nhajc.android.ui.admin.CatalogActionRow
import com.nhajc.android.ui.admin.ReleaseCard
import com.nhajc.android.ui.admin.ReorderSongRow
import com.nhajc.android.ui.admin.message
import com.nhajc.android.ui.admin.songId
import com.nhajc.android.ui.admin.songKey
import com.nhajc.android.ui.theme.NhajcTheme
import kotlin.uuid.Uuid
import kotlinx.datetime.LocalDate
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun AdminReleaseScreen(
    releaseId: Uuid,
    saved: Boolean,
    onBack: () -> Unit,
    onEdit: (Uuid) -> Unit,
    onUpload: (Uuid) -> Unit,
    onDeleted: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AdminReleaseViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Covered entries leave composition, so this also reloads after returning from a form or upload.
    LaunchedEffect(releaseId, viewModel) { viewModel.load(releaseId, saved) }
    LaunchedEffect(uiState.deleted) { if (uiState.deleted) onDeleted() }
    BackHandler(enabled = uiState.busy || uiState.songOrder != null) {
        if (!uiState.busy) viewModel.cancelReorder()
    }
    AdminReleaseScreen(
        uiState = uiState,
        onBack = onBack,
        onRetry = viewModel::refresh,
        onEdit = onEdit,
        onUpload = onUpload,
        onDeleteReleaseRequest = viewModel::onDeleteReleaseRequest,
        onDeleteSongRequest = viewModel::onDeleteSongRequest,
        onDelete = viewModel::delete,
        onBeginReorder = viewModel::beginReorder,
        onCancelReorder = viewModel::cancelReorder,
        onMoveSong = viewModel::moveSong,
        onSaveOrder = viewModel::saveOrder,
        onEditSong = viewModel::editSong,
        onSongTitleChange = viewModel::onSongTitleChange,
        onSongDescriptionChange = viewModel::onSongDescriptionChange,
        onAddSongArtist = viewModel::onAddSongArtist,
        onRemoveSongArtist = viewModel::onRemoveSongArtist,
        onMoveSongArtist = viewModel::onMoveSongArtist,
        onPickerQueryChange = viewModel::onPickerQueryChange,
        onLoadMoreArtists = viewModel::loadMoreArtists,
        onSaveSong = viewModel::saveSong,
        modifier = modifier
    )
}

@Composable
private fun AdminReleaseScreen(
    uiState: AdminReleaseUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onEdit: (Uuid) -> Unit,
    onUpload: (Uuid) -> Unit,
    onDeleteReleaseRequest: (Boolean) -> Unit,
    onDeleteSongRequest: (AdminSong?) -> Unit,
    onDelete: () -> Unit,
    onBeginReorder: () -> Unit,
    onCancelReorder: () -> Unit,
    onMoveSong: (Uuid, Uuid) -> Unit,
    onSaveOrder: () -> Unit,
    onEditSong: (AdminSong?) -> Unit,
    onSongTitleChange: (String) -> Unit,
    onSongDescriptionChange: (String) -> Unit,
    onAddSongArtist: (ArtistSummary) -> Unit,
    onRemoveSongArtist: (ArtistSummary) -> Unit,
    onMoveSongArtist: (ArtistSummary, Int) -> Unit,
    onPickerQueryChange: (String) -> Unit,
    onLoadMoreArtists: () -> Unit,
    onSaveSong: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        onMoveSong(songId(from.key), songId(to.key))
    }
    LaunchedEffect(uiState.error) { if (uiState.error != null) listState.animateScrollToItem(0) }
    val busy = uiState.busy
    val detail = uiState.release
    uiState.editingSong?.let { song ->
        SongEditDialog(
            song = song,
            uiState = uiState,
            onTitleChange = onSongTitleChange,
            onDescriptionChange = onSongDescriptionChange,
            onAddArtist = onAddSongArtist,
            onRemoveArtist = onRemoveSongArtist,
            onMoveArtist = onMoveSongArtist,
            onPickerQueryChange = onPickerQueryChange,
            onLoadMoreArtists = onLoadMoreArtists,
            onDelete = { onDeleteSongRequest(song) },
            onSave = onSaveSong,
            onDismiss = { onEditSong(null) }
        )
    }
    uiState.deletingSong?.let { song ->
        AdminDeleteDialog(
            title = song.title,
            message = R.string.manage_delete_song,
            error = uiState.error,
            busy = busy,
            onConfirm = onDelete,
            onDismiss = { onDeleteSongRequest(null) }
        )
    }
    if (uiState.confirmDeleteRelease && detail != null) {
        AdminDeleteDialog(
            title = detail.release.title,
            message = R.string.manage_delete_release,
            error = uiState.error,
            busy = busy,
            onConfirm = onDelete,
            onDismiss = { onDeleteReleaseRequest(false) }
        )
    }
    AdminScaffold(
        stringResource(R.string.search_releases),
        onBack,
        modifier,
        backEnabled = !busy,
        listState = listState
    ) {
        if (uiState.saved) item { AdminSavedBanner() }
        uiState.error?.let { error -> item { AdminErrorMessage(error, if (busy) null else onRetry) } }
        if (uiState.loading) {
            item { AdminLoading() }
        } else if (detail != null) {
            item {
                ReleaseCard(detail.release)
                if (uiState.songOrder == null) {
                    CatalogActionRow(busy, { onEdit(detail.release.id) }, { onDeleteReleaseRequest(true) })
                }
            }
            if (uiState.songOrder == null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onUpload(detail.release.id) },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.QueueMusic, null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.admin_upload_song))
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.search_songs),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (uiState.songOrder == null && detail.songs.size > 1) {
                        TextButton(enabled = !busy, onClick = onBeginReorder) {
                            Text(stringResource(R.string.admin_reorder))
                        }
                    }
                }
            }
            if (detail.songs.isEmpty()) item { Text(stringResource(R.string.admin_no_songs)) }
            val ordered = uiState.songOrder?.let { ids ->
                val songs = detail.songs.associateBy { it.id }
                ids.mapNotNull { songs[it] }
            }
            if (ordered != null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.admin_reorder_hint),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(enabled = !busy && !reorderState.isAnyItemDragging, onClick = onSaveOrder) {
                                Text(stringResource(R.string.admin_save_order))
                            }
                            TextButton(enabled = !busy, onClick = onCancelReorder) {
                                Text(stringResource(R.string.admin_cancel_order))
                            }
                        }
                    }
                }
                items(ordered, key = { songKey(it.id) }) { song ->
                    val index = ordered.indexOfFirst { it.id == song.id }
                    ReorderableItem(reorderState, key = songKey(song.id), enabled = !busy) { dragging ->
                        ReorderSongRow(
                            song,
                            index + 1,
                            ordered.getOrNull(index - 1)?.id,
                            ordered.getOrNull(index + 1)?.id,
                            dragging,
                            !busy,
                            onMoveSong
                        )
                    }
                }
            } else {
                items(detail.songs, key = { songKey(it.id) }) { song ->
                    SongRow(song, enabled = !busy) { onEditSong(song) }
                }
            }
        }
    }
}

@Composable
private fun SongRow(song: AdminSong, enabled: Boolean, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
        headlineContent = { Text(song.title) },
        leadingContent = { Text(song.trackNumber.toString()) },
        supportingContent = {
            Column {
                if (song.artists.isNotEmpty()) {
                    Text(song.artists.joinToString(", ") { it.name })
                }
                song.description?.let {
                    Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        },
        trailingContent = {
            val minutes = song.durationSeconds / 60
            val seconds = (song.durationSeconds % 60).toString().padStart(2, '0')
            Text("$minutes:$seconds")
        }
    )
}

@Composable
private fun SongEditDialog(
    song: AdminSong,
    uiState: AdminReleaseUiState,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onAddArtist: (ArtistSummary) -> Unit,
    onRemoveArtist: (ArtistSummary) -> Unit,
    onMoveArtist: (ArtistSummary, Int) -> Unit,
    onPickerQueryChange: (String) -> Unit,
    onLoadMoreArtists: () -> Unit,
    onDelete: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val busy = uiState.busy
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.manage_edit_title, song.title)) },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    uiState.songTitle,
                    onTitleChange,
                    label = { Text(stringResource(R.string.admin_title)) },
                    enabled = !busy,
                    isError = uiState.songTitle.trim().length !in 1..255,
                    singleLine = true
                )
                OutlinedTextField(
                    uiState.songDescription,
                    onDescriptionChange,
                    label = { Text(stringResource(R.string.manage_description)) },
                    enabled = !busy,
                    isError = uiState.songDescription.length > 4000
                )
                uiState.songArtists.forEachIndexed { index, artist ->
                    val upLabel = stringResource(R.string.manage_move_up, artist.name)
                    val downLabel = stringResource(R.string.manage_move_down, artist.name)
                    val removeLabel = stringResource(R.string.manage_remove_item, artist.name)
                    Row {
                        Text(artist.name, Modifier.weight(1f))
                        TextButton(
                            modifier = Modifier.semantics { contentDescription = upLabel },
                            enabled = !busy && index > 0,
                            onClick = { onMoveArtist(artist, -1) }
                        ) { Text("↑") }
                        TextButton(
                            modifier = Modifier.semantics { contentDescription = downLabel },
                            enabled = !busy && index < uiState.songArtists.lastIndex,
                            onClick = { onMoveArtist(artist, 1) }
                        ) { Text("↓") }
                        TextButton(
                            modifier = Modifier.semantics { contentDescription = removeLabel },
                            enabled = !busy,
                            onClick = { onRemoveArtist(artist) }
                        ) { Text("×") }
                    }
                }
                OutlinedTextField(
                    uiState.pickerQuery,
                    onPickerQueryChange,
                    label = { Text(stringResource(R.string.admin_find_artist)) },
                    enabled = !busy
                )
                uiState.pickerArtists.filterNot { candidate ->
                    uiState.songArtists.any { it.id == candidate.id }
                }.forEach { artist ->
                    TextButton(
                        enabled = !busy && uiState.songArtists.size < 20,
                        onClick = { onAddArtist(artist) }
                    ) { Text("+ ${artist.name}") }
                }
                if (uiState.morePickerArtists) {
                    TextButton(enabled = !uiState.loadingPicker, onClick = onLoadMoreArtists) {
                        Text(stringResource(R.string.search_load_more))
                    }
                }
                uiState.error?.let { Text(stringResource(it.message()), color = MaterialTheme.colorScheme.error) }
                TextButton(enabled = !busy, onClick = onDelete) { Text(stringResource(R.string.manage_delete)) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && uiState.songTitle.trim().length in 1..255 &&
                    uiState.songDescription.length <= 4000 && uiState.songArtists.size in 1..20,
                onClick = onSave
            ) { Text(stringResource(R.string.manage_save)) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Preview(name = "Admin Release Light", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Admin Release Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AdminReleaseScreenPreview() {
    val artist = ArtistSummary(Uuid.random(), "Artist One", null)
    val release = Release(
        id = Uuid.random(),
        title = "First Album",
        releaseType = ReleaseType.ALBUM,
        releaseDate = LocalDate(2026, 1, 1),
        coverUrl = null,
        artists = listOf(artist),
        songCount = 2,
        isSaved = false
    )
    NhajcTheme(darkTheme = isSystemInDarkTheme()) {
        AdminReleaseScreen(
            uiState = AdminReleaseUiState(
                release = AdminReleaseDetail(
                    release,
                    listOf(
                        AdminSong("Opening", 1, 185, Uuid.random(), artists = listOf(artist)),
                        AdminSong("Closing", 2, 242, Uuid.random(), artists = listOf(artist))
                    )
                ),
                loading = false
            ),
            onBack = {},
            onRetry = {},
            onEdit = {},
            onUpload = {},
            onDeleteReleaseRequest = {},
            onDeleteSongRequest = {},
            onDelete = {},
            onBeginReorder = {},
            onCancelReorder = {},
            onMoveSong = { _, _ -> },
            onSaveOrder = {},
            onEditSong = {},
            onSongTitleChange = {},
            onSongDescriptionChange = {},
            onAddSongArtist = {},
            onRemoveSongArtist = {},
            onMoveSongArtist = { _, _ -> },
            onPickerQueryChange = {},
            onLoadMoreArtists = {},
            onSaveSong = {}
        )
    }
}
