package com.nhajc.android.ui.playlist.playlist

import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nhajc.android.R
import com.nhajc.android.data.model.ArtistSummary
import com.nhajc.android.data.model.Playlist
import com.nhajc.android.data.model.PlaylistEdit
import com.nhajc.android.data.model.PlaylistError
import com.nhajc.android.data.model.Song
import com.nhajc.android.data.model.UserSummary
import com.nhajc.android.ui.common.CollectionHeader
import com.nhajc.android.ui.common.CoverImage
import com.nhajc.android.ui.common.DownloadMenuItem
import com.nhajc.android.ui.common.SaveButton
import com.nhajc.android.ui.common.SongRow
import com.nhajc.android.ui.library.message
import com.nhajc.android.ui.playlist.addtoplaylist.AddToPlaylistScreen
import com.nhajc.android.ui.theme.NhajcTheme
import kotlin.time.Instant
import kotlin.uuid.Uuid
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun PlaylistScreen(
    playlistId: Uuid,
    onBack: () -> Unit,
    viewModel: PlaylistViewModel = hiltViewModel<PlaylistViewModel, PlaylistViewModel.Factory>(
        creationCallback = { factory -> factory.create(playlistId) }
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.isDeleted) {
        if (uiState.isDeleted) {
            onBack()
        }
    }
    LaunchedEffect(uiState.copiedId) { if (uiState.copiedId != null) onBack() }

    PlaylistScreen(
        uiState = uiState,
        onBack = onBack,
        onRetry = viewModel::refresh,
        onPlayClick = viewModel::onPlayClick,
        onShuffleClick = viewModel::onShuffleClick,
        onSaveClick = viewModel::onSaveClick,
        onSongClick = viewModel::onSongClick,
        onFavoriteClick = viewModel::onFavoriteClick,
        onSongDownloadClick = viewModel::onSongDownloadClick,
        onDownloadClick = viewModel::onDownloadClick,
        onRemoveDownloadClick = viewModel::onRemoveDownloadClick,
        onDeleteClick = viewModel::onDeleteClick,
        onDeleteDismiss = viewModel::onDeleteDismiss,
        onDeleteConfirm = viewModel::onDeleteConfirm,
        onEditClick = viewModel::onEditClick,
        onEditTitleChange = viewModel::onEditTitleChange,
        onEditPrivacyChange = viewModel::onEditPrivacyChange,
        onEditConfirm = viewModel::onEditConfirm,
        onEditDismiss = viewModel::onEditDismiss,
        onEditImage = viewModel::onEditImage,
        onEditRemove = viewModel::onEditRemove,
        onEditMove = viewModel::onEditMove,
        onEditReload = viewModel::loadEditor,
        onCopy = viewModel::onCopyClick,
        onErrorShown = viewModel::onErrorShown
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaylistScreen(
    uiState: PlaylistUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlayClick: () -> Unit,
    onShuffleClick: () -> Unit,
    onSaveClick: () -> Unit,
    onSongClick: (index: Int) -> Unit,
    onFavoriteClick: (Song) -> Unit,
    onSongDownloadClick: (Song) -> Unit,
    onDownloadClick: () -> Unit,
    onRemoveDownloadClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onDeleteDismiss: () -> Unit,
    onDeleteConfirm: () -> Unit,
    onEditClick: () -> Unit,
    onEditTitleChange: (String) -> Unit,
    onEditPrivacyChange: (Boolean) -> Unit,
    onEditConfirm: () -> Unit,
    onEditDismiss: () -> Unit,
    onErrorShown: () -> Unit,
    modifier: Modifier = Modifier,
    onEditImage: (Uri) -> Unit = {},
    onEditRemove: (Uuid) -> Unit = {},
    onEditMove: (Uuid, Uuid) -> Unit = { _, _ -> },
    onEditReload: () -> Unit = {},
    onCopy: () -> Unit = {}
) {
    val playlist = uiState.playlist
    val playlistListState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    var addingSong by remember { mutableStateOf<Song?>(null) }
    val isEditing = uiState.isOwned && uiState.isEditOpen
    var confirmDiscard by rememberSaveable(isEditing) { mutableStateOf(false) }

    val errorMessage = uiState.error?.let { stringResource(it.message()) }
        ?: uiState.favoriteError?.let { stringResource(it.message()) }

    fun closeEditor() {
        if (uiState.isSavingEdit) return
        if (uiState.hasEditChanges) confirmDiscard = true else onEditDismiss()
    }

    BackHandler(enabled = isEditing) { closeEditor() }

    LaunchedEffect(errorMessage, playlist == null) {
        if (errorMessage != null && playlist != null) {
            snackbarHostState.showSnackbar(errorMessage)
            onErrorShown()
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { if (isEditing) Text(stringResource(R.string.edit_playlist)) },
                navigationIcon = {
                    IconButton(
                        onClick = { if (isEditing) closeEditor() else onBack() },
                        enabled = !isEditing || !uiState.isSavingEdit
                    ) {
                        Icon(
                            if (isEditing) Icons.Outlined.Close else Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(if (isEditing) R.string.cancel else R.string.back)
                        )
                    }
                },
                actions = {
                    if (isEditing) {
                        TextButton(onClick = onEditConfirm, enabled = uiState.canSaveEdit) {
                            val label = if (uiState.isSavingEdit) {
                                R.string.playlist_saving_changes
                            } else {
                                R.string.playlist_save_changes
                            }
                            Text(stringResource(label))
                        }
                    } else if (playlist != null) {
                        PlaylistMenuButton(
                            isOwned = uiState.isOwned,
                            canDownload = uiState.canDownload,
                            canRemoveDownload = uiState.canRemoveDownload,
                            downloadActionsEnabled = !uiState.isDownloading,
                            onDownloadClick = onDownloadClick,
                            onRemoveDownloadClick = onRemoveDownloadClick,
                            onEditClick = onEditClick,
                            onCopy = onCopy,
                            onDeleteClick = onDeleteClick
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .consumeWindowInsets(innerPadding)

        when {
            isEditing -> PlaylistEditor(
                draft = uiState.editDraft,
                loading = uiState.loadingEdit,
                saving = uiState.isSavingEdit,
                editError = uiState.editError,
                needsReload = uiState.editNeedsReload,
                onTitleChange = onEditTitleChange,
                onPrivacyChange = onEditPrivacyChange,
                onImage = onEditImage,
                onRemove = onEditRemove,
                onMove = onEditMove,
                onReload = onEditReload,
                modifier = contentModifier
            )

            playlist != null -> PlaylistContent(
                playlist = playlist,
                listState = playlistListState,
                songs = uiState.songs,
                downloadProgress = uiState.downloadProgress,
                isOwned = uiState.isOwned,
                isUpdatingSave = uiState.isUpdatingSave,
                onPlayClick = onPlayClick,
                onShuffleClick = onShuffleClick,
                onSaveClick = onSaveClick,
                onSongClick = onSongClick,
                onFavoriteClick = onFavoriteClick,
                onAddToPlaylistClick = { song -> addingSong = song },
                onSongDownloadClick = onSongDownloadClick,
                modifier = contentModifier
            )

            errorMessage != null -> Column(
                modifier = contentModifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = errorMessage, textAlign = TextAlign.Center)

                OutlinedButton(onClick = onRetry) {
                    Text(stringResource(R.string.try_again))
                }
            }

            else -> Box(modifier = contentModifier, contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
    }

    if (uiState.isDeleteOpen && playlist != null) {
        DeletePlaylistDialog(
            title = playlist.title,
            isDeleting = uiState.isDeleting,
            onConfirm = onDeleteConfirm,
            onDismiss = onDeleteDismiss
        )
    }

    if (isEditing && confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.playlist_discard_changes)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onEditDismiss()
                }) {
                    Text(stringResource(R.string.playlist_discard))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) {
                    Text(stringResource(R.string.playlist_keep_editing))
                }
            }
        )
    }

    AddToPlaylistScreen(
        song = addingSong,
        snackbarHostState = snackbarHostState,
        onDismiss = { addingSong = null }
    )
}

@Composable
private fun PlaylistContent(
    playlist: Playlist,
    listState: LazyListState,
    songs: List<Song>,
    downloadProgress: Map<Uuid, Float>,
    isOwned: Boolean,
    isUpdatingSave: Boolean,
    onPlayClick: () -> Unit,
    onShuffleClick: () -> Unit,
    onSaveClick: () -> Unit,
    onSongClick: (index: Int) -> Unit,
    onFavoriteClick: (Song) -> Unit,
    onAddToPlaylistClick: (Song) -> Unit,
    onSongDownloadClick: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    val subtitle = if (playlist.isRemoteRemoved) {
        stringResource(R.string.playlist_unavailable)
    } else {
        pluralStringResource(R.plurals.playlist_subtitle, songs.size, songs.size)
    }

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        item {
            CollectionHeader(
                title = playlist.title,
                subtitle = subtitle,
                coverUrl = playlist.coverUrl,
                fallbackIcon = Icons.AutoMirrored.Outlined.QueueMusic,
                isPlayEnabled = songs.isNotEmpty(),
                onShuffleClick = onShuffleClick,
                onPlayClick = onPlayClick,
                byline = { OwnerLine(playlist.owner, playlist.isPrivate) },
                actions = {
                    if (!isOwned) {
                        SaveButton(
                            isSaved = playlist.isSaved,
                            enabled = !isUpdatingSave,
                            onClick = onSaveClick
                        )
                    }
                }
            )
        }

        if (songs.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.no_songs),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        itemsIndexed(songs, key = { _, song -> song.id.toString() }) { index, song ->
            SongRow(
                number = index + 1,
                song = song,
                showCover = true,
                downloadProgress = downloadProgress[song.id],
                onClick = { onSongClick(index) },
                onFavoriteClick = { onFavoriteClick(song) },
                onAddToPlaylistClick = { onAddToPlaylistClick(song) },
                onDownloadClick = { onSongDownloadClick(song) }
            )
        }
    }
}

@Composable
private fun OwnerLine(owner: UserSummary, isPrivate: Boolean) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CoverImage(
            url = owner.avatarUrl,
            fallbackIcon = Icons.Outlined.Person,
            modifier = Modifier.size(24.dp),
            shape = CircleShape
        )

        Text(
            text = owner.username,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (isPrivate) {
            Icon(
                Icons.Outlined.Lock,
                contentDescription = stringResource(R.string.private_playlist),
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PlaylistMenuButton(
    isOwned: Boolean,
    canDownload: Boolean,
    canRemoveDownload: Boolean,
    downloadActionsEnabled: Boolean,
    onDownloadClick: () -> Unit,
    onRemoveDownloadClick: () -> Unit,
    onEditClick: () -> Unit,
    onCopy: () -> Unit,
    onDeleteClick: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                Icons.Outlined.MoreVert,
                contentDescription = stringResource(R.string.more_options)
            )
        }

        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.playlist_save_copy)) },
                leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                onClick = {
                    expanded = false
                    onCopy()
                }
            )

            if (canDownload) {
                DownloadMenuItem(
                    isRemove = false,
                    enabled = downloadActionsEnabled,
                    onClick = {
                        expanded = false
                        onDownloadClick()
                    }
                )
            }

            if (canRemoveDownload) {
                DownloadMenuItem(
                    isRemove = true,
                    enabled = downloadActionsEnabled,
                    onClick = {
                        expanded = false
                        onRemoveDownloadClick()
                    }
                )
            }

            if (isOwned) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.edit_playlist)) },
                    leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onEditClick()
                    }
                )

                DropdownMenuItem(
                    text = { Text(stringResource(R.string.delete_playlist)) },
                    leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onDeleteClick()
                    }
                )
            }
        }
    }
}

@Composable
private fun DeletePlaylistDialog(title: String, isDeleting: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_playlist)) },
        text = { Text(stringResource(R.string.delete_playlist_message, title)) },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !isDeleting) {
                Text(stringResource(R.string.delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isDeleting) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

private const val MAX_TITLE_LENGTH = 255

@Composable
fun NewPlaylistDialog(isCreating: Boolean, error: PlaylistError?, onCreate: (String) -> Unit, onDismiss: () -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.new_playlist)) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { value ->
                    if (value.length <= MAX_TITLE_LENGTH) {
                        title = value
                    }
                },
                label = { Text(stringResource(R.string.playlist_name)) },
                singleLine = true,
                isError = error != null,
                supportingText = {
                    if (error != null) {
                        Text(stringResource(error.message()))
                    }
                }
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(title.trim()) },
                enabled = title.isNotBlank() && !isCreating
            ) {
                Text(stringResource(R.string.create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isCreating) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@StringRes
fun PlaylistError.message(): Int = when (this) {
    PlaylistError.INVALID_INPUT -> R.string.error_invalid_input
    PlaylistError.INVALID_IMAGE -> R.string.error_invalid_image
    PlaylistError.LIMIT_REACHED -> R.string.error_playlist_limit
    PlaylistError.FULL -> R.string.error_playlist_full
    PlaylistError.SONGS_UNAVAILABLE -> R.string.error_playlist_songs_unavailable
    PlaylistError.CONFLICT -> R.string.playlist_changed
    PlaylistError.FORBIDDEN -> R.string.error_forbidden
    PlaylistError.NOT_FOUND -> R.string.error_not_found
    PlaylistError.SESSION_ENDED -> R.string.error_session_ended
    PlaylistError.NETWORK -> R.string.error_network
    PlaylistError.INVALID_RESPONSE -> R.string.error_invalid_response
    PlaylistError.SERVER -> R.string.error_server
}

@Preview(name = "Playlist Light", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Playlist Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PlaylistScreenPreview() {
    val artist = ArtistSummary(Uuid.random(), "Kite Theory", null)

    val playlist = Playlist(
        id = Uuid.random(),
        title = "Late Night Mix",
        coverUrl = null,
        isPrivate = true,
        owner = UserSummary(Uuid.random(), "karas", null),
        isSaved = true
    )

    val songs = listOf("Static Bloom", "Night Relay", "Orange Wire").mapIndexed { index, title ->
        val favoritedAt = Instant.fromEpochMilliseconds(0).takeIf { index == 1 }
        Song(
            id = Uuid.random(),
            title = title,
            trackNumber = index + 1,
            durationSeconds = 200 + index * 17,
            artists = listOf(artist),
            releaseId = Uuid.random(),
            releaseTitle = "Glass Antenna",
            coverUrl = null,
            lastActivityAt = favoritedAt,
            favoritedAt = favoritedAt
        )
    }

    NhajcTheme(darkTheme = isSystemInDarkTheme()) {
        PlaylistScreen(
            uiState = PlaylistUiState(playlist = playlist, songs = songs, isOwned = true),
            onBack = {},
            onRetry = {},
            onPlayClick = {},
            onShuffleClick = {},
            onSaveClick = {},
            onSongClick = {},
            onFavoriteClick = {},
            onSongDownloadClick = {},
            onDownloadClick = {},
            onRemoveDownloadClick = {},
            onDeleteClick = {},
            onDeleteDismiss = {},
            onDeleteConfirm = {},
            onEditClick = {},
            onEditTitleChange = {},
            onEditPrivacyChange = {},
            onEditConfirm = {},
            onEditDismiss = {},
            onErrorShown = {}
        )
    }
}

@Composable
private fun PlaylistEditor(
    draft: PlaylistEdit?,
    loading: Boolean,
    saving: Boolean,
    editError: PlaylistError?,
    needsReload: Boolean,
    onTitleChange: (String) -> Unit,
    onPrivacyChange: (Boolean) -> Unit,
    onImage: (Uri) -> Unit,
    onRemove: (Uuid) -> Unit,
    onMove: (Uuid, Uuid) -> Unit,
    onReload: () -> Unit,
    modifier: Modifier = Modifier
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(onImage)
    }
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        onMove(Uuid.parse(from.key as String), Uuid.parse(to.key as String))
    }
    val enabled = !loading && !saving

    Column(modifier.imePadding()) {
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (editError != null) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(stringResource(editError.message()), color = MaterialTheme.colorScheme.error)
                if (needsReload || draft == null) {
                    TextButton(enabled = enabled, onClick = onReload) {
                        Text(stringResource(if (needsReload) R.string.playlist_reload_editor else R.string.try_again))
                    }
                }
            }
        }

        if (draft != null) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                item {
                    PlaylistEditFields(draft, enabled, onTitleChange, onPrivacyChange) {
                        picker.launch(arrayOf("image/jpeg", "image/png"))
                    }
                }

                if (draft.songs.isEmpty()) {
                    item { Text(stringResource(R.string.no_songs), Modifier.padding(16.dp)) }
                }

                itemsIndexed(draft.songs, key = { _, song -> song.id.toString() }) { index, song ->
                    ReorderableItem(reorderState, key = song.id.toString(), enabled = enabled) { dragging ->
                        val upLabel = stringResource(R.string.manage_move_up, song.title)
                        val downLabel = stringResource(R.string.manage_move_down, song.title)
                        val dragLabel = stringResource(R.string.playlist_drag_song, song.title)
                        val actions = buildList {
                            if (enabled) {
                                draft.songs.getOrNull(index - 1)?.let { previous ->
                                    add(
                                        CustomAccessibilityAction(upLabel) {
                                            onMove(song.id, previous.id)
                                            true
                                        }
                                    )
                                }
                                draft.songs.getOrNull(index + 1)?.let { next ->
                                    add(
                                        CustomAccessibilityAction(downLabel) {
                                            onMove(song.id, next.id)
                                            true
                                        }
                                    )
                                }
                            }
                        }
                        ListItem(
                            headlineContent = { Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Text(
                                    song.artists.joinToString(", ") { it.name },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingContent = {
                                IconButton(onClick = { onRemove(song.id) }, enabled = enabled) {
                                    Icon(
                                        Icons.Outlined.RemoveCircleOutline,
                                        contentDescription = stringResource(R.string.manage_remove_item, song.title)
                                    )
                                }
                            },
                            trailingContent = {
                                Icon(
                                    Icons.Outlined.DragHandle,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .draggableHandle(enabled = enabled)
                                        .semantics {
                                            contentDescription = dragLabel
                                            customActions = actions
                                        }
                                        .padding(12.dp)
                                )
                            },
                            colors = ListItemDefaults.colors(
                                containerColor = if (dragging) {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistEditFields(
    draft: PlaylistEdit,
    enabled: Boolean,
    onTitleChange: (String) -> Unit,
    onPrivacyChange: (Boolean) -> Unit,
    onChooseCover: () -> Unit
) {
    val privacyLabel = stringResource(R.string.private_playlist)
    val invalidTitle = draft.title.trim().length !in 1..255
    val privacyDescription = if (draft.isPrivate) {
        R.string.playlist_private_description
    } else {
        R.string.playlist_public_description
    }

    Column(
        Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (draft.image != null) {
                AsyncImage(draft.image, stringResource(R.string.manage_current_image), Modifier.size(96.dp))
            } else {
                CoverImage(draft.coverUrl, Icons.AutoMirrored.Outlined.QueueMusic, Modifier.size(96.dp))
            }
            TextButton(onClick = onChooseCover, enabled = enabled) {
                Text(stringResource(R.string.playlist_change_cover))
            }
        }
        OutlinedTextField(
            value = draft.title,
            onValueChange = onTitleChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.playlist_name)) },
            singleLine = true,
            enabled = enabled,
            isError = invalidTitle,
            supportingText = if (invalidTitle) {
                { Text(stringResource(R.string.playlist_title_rules)) }
            } else {
                null
            }
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(privacyLabel)
                Text(
                    stringResource(privacyDescription),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Switch(
                checked = draft.isPrivate,
                onCheckedChange = onPrivacyChange,
                modifier = Modifier.semantics { contentDescription = privacyLabel },
                enabled = enabled
            )
        }
    }
}
