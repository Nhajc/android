package com.nhajc.android.ui.admin.upload

import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nhajc.android.R
import com.nhajc.android.data.model.AdminError
import com.nhajc.android.data.model.AdminFile
import com.nhajc.android.data.model.AdminSong
import com.nhajc.android.data.model.AdminValidation
import com.nhajc.android.data.model.ArtistSummary
import com.nhajc.android.data.model.UploadQueueItem
import com.nhajc.android.data.model.UploadStatus
import com.nhajc.android.ui.admin.AdminErrorMessage
import com.nhajc.android.ui.admin.AdminLoading
import com.nhajc.android.ui.admin.AdminScaffold
import com.nhajc.android.ui.admin.ReleaseCard
import com.nhajc.android.ui.admin.ReorderSongRow
import com.nhajc.android.ui.admin.label
import com.nhajc.android.ui.admin.message
import com.nhajc.android.ui.admin.songId
import com.nhajc.android.ui.admin.songKey
import com.nhajc.android.ui.theme.NhajcTheme
import kotlin.uuid.Uuid
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.ReorderableLazyListState
import sh.calvin.reorderable.rememberReorderableLazyListState

/**
 * Uploads songs to a release in two steps: the queue, then the review that publishes them.
 * [onBusyChanged] reports work that leaving this page would lose, so navigation can be locked.
 */
@Composable
fun AdminUploadScreen(
    releaseId: Uuid,
    onBack: () -> Unit,
    onPublished: () -> Unit,
    onBusyChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AdminUploadViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        viewModel.selectAudioFiles(uris)
    }
    LaunchedEffect(releaseId, viewModel) { viewModel.start(releaseId) }
    LaunchedEffect(uiState.published) { if (uiState.published) onPublished() }
    LaunchedEffect(uiState.discarded) { if (uiState.discarded) onBack() }
    LaunchedEffect(uiState.busy, uiState.hasStaged) { onBusyChanged(uiState.busy || uiState.hasStaged) }
    DisposableEffect(Unit) { onDispose { onBusyChanged(false) } }
    val back = {
        when {
            uiState.busy -> Unit
            uiState.reviewing -> viewModel.closeReview()
            uiState.hasStaged -> viewModel.onDiscardRequest(true)
            else -> onBack()
        }
    }
    BackHandler(enabled = uiState.busy || uiState.reviewing || uiState.hasStaged) { back() }
    AdminUploadScreen(
        uiState = uiState,
        onBack = back,
        onRetry = viewModel::retry,
        onPickFiles = { audioPicker.launch(arrayOf("*/*")) },
        onTitleChange = viewModel::onTitleChange,
        onRemoveQueued = viewModel::removeQueued,
        onRetryQueued = viewModel::retryQueued,
        onStartQueue = viewModel::startQueue,
        onReview = viewModel::reviewUploads,
        onEditUpload = viewModel::editUpload,
        onDescriptionChange = viewModel::onDescriptionChange,
        onAddArtist = viewModel::onAddArtist,
        onRemoveArtist = viewModel::onRemoveArtist,
        onMoveArtist = viewModel::onMoveArtist,
        onPickerQueryChange = viewModel::onPickerQueryChange,
        onLoadMoreArtists = viewModel::loadMoreArtists,
        onMoveSong = viewModel::moveSong,
        onSave = viewModel::saveUploads,
        onDiscard = viewModel::discardUploads,
        onKeepEditing = { viewModel.onDiscardRequest(false) },
        modifier = modifier
    )
}

@Composable
private fun AdminUploadScreen(
    uiState: AdminUploadUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPickFiles: () -> Unit,
    onTitleChange: (Uuid, String) -> Unit,
    onRemoveQueued: (Uuid) -> Unit,
    onRetryQueued: (Uuid) -> Unit,
    onStartQueue: () -> Unit,
    onReview: () -> Unit,
    onEditUpload: (Uuid?) -> Unit,
    onDescriptionChange: (Uuid, String) -> Unit,
    onAddArtist: (ArtistSummary) -> Unit,
    onRemoveArtist: (Uuid) -> Unit,
    onMoveArtist: (Uuid, Int) -> Unit,
    onPickerQueryChange: (String) -> Unit,
    onLoadMoreArtists: () -> Unit,
    onMoveSong: (Uuid, Uuid) -> Unit,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
    onKeepEditing: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        onMoveSong(songId(from.key), songId(to.key))
    }
    LaunchedEffect(uiState.reviewing) { listState.scrollToItem(0) }
    LaunchedEffect(uiState.editingUpload) {
        if (uiState.reviewing && uiState.editingUpload != null) listState.animateScrollToItem(0)
    }
    LaunchedEffect(uiState.error) { if (uiState.error != null) listState.animateScrollToItem(0) }
    if (uiState.confirmDiscard) {
        AlertDialog(
            onDismissRequest = onKeepEditing,
            title = { Text(stringResource(R.string.admin_discard_title)) },
            text = { Text(stringResource(R.string.admin_discard_hint)) },
            confirmButton = {
                TextButton(enabled = !uiState.busy, onClick = onDiscard) {
                    Text(stringResource(R.string.admin_discard))
                }
            },
            dismissButton = {
                TextButton(enabled = !uiState.busy, onClick = onKeepEditing) {
                    Text(stringResource(R.string.admin_keep_editing))
                }
            }
        )
    }
    AdminScaffold(
        stringResource(if (uiState.reviewing) R.string.admin_review_songs else R.string.admin_upload_song),
        onBack,
        modifier,
        backEnabled = !uiState.busy,
        listState = listState
    ) {
        uiState.error?.let { error ->
            val retryable = !uiState.busy && (uiState.reviewing || uiState.release == null)
            item { AdminErrorMessage(error, if (retryable) onRetry else null) }
        }
        when {
            uiState.loading -> item { AdminLoading() }

            uiState.reviewing -> reviewContent(
                uiState,
                reorderState,
                onEditUpload,
                onTitleChange,
                onDescriptionChange,
                onAddArtist,
                onRemoveArtist,
                onMoveArtist,
                onPickerQueryChange,
                onLoadMoreArtists,
                onMoveSong,
                onSave
            )

            else -> queueContent(
                uiState,
                onPickFiles,
                onTitleChange,
                onRemoveQueued,
                onRetryQueued,
                onStartQueue,
                onReview
            )
        }
    }
}

private fun LazyListScope.queueContent(
    uiState: AdminUploadUiState,
    onPickFiles: () -> Unit,
    onTitleChange: (Uuid, String) -> Unit,
    onRemoveQueued: (Uuid) -> Unit,
    onRetryQueued: (Uuid) -> Unit,
    onStartQueue: () -> Unit,
    onReview: () -> Unit
) {
    item {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            uiState.release?.release?.let { ReleaseCard(it) }
            Text(stringResource(R.string.admin_queue_hint), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = onPickFiles, enabled = !uiState.busy, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.admin_choose_files))
            }
            if (uiState.queue.isNotEmpty()) {
                Text(
                    stringResource(
                        R.string.admin_queue_summary,
                        uiState.queue.count { it.status == UploadStatus.DONE },
                        uiState.queue.size
                    )
                )
                if (uiState.busy) {
                    Text(
                        stringResource(R.string.admin_queue_keep_open),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (!uiState.busy && uiState.queue.any { it.status == UploadStatus.WAITING }) {
                Button(onClick = onStartQueue, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.admin_start_queue))
                }
            }
            if (!uiState.busy && uiState.queue.any { it.status == UploadStatus.DONE }) {
                Button(onClick = onReview, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.admin_review_songs))
                }
            }
        }
    }
    items(uiState.queue, key = { it.id.toString() }) { item ->
        UploadQueueRow(item, uiState.busy, onTitleChange, onRemoveQueued, onRetryQueued)
    }
}

@Composable
private fun UploadQueueRow(
    item: UploadQueueItem,
    busy: Boolean,
    onTitleChange: (Uuid, String) -> Unit,
    onRemove: (Uuid) -> Unit,
    onRetry: (Uuid) -> Unit
) {
    OutlinedCard(Modifier.fillMaxWidth().testTag("upload-queue:${item.id}"), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                when (item.status) {
                    UploadStatus.UPLOADING, UploadStatus.PROCESSING -> CircularProgressIndicator(
                        Modifier.size(24.dp).testTag("queue-spinner:${item.id}"),
                        strokeWidth = 2.dp
                    )

                    UploadStatus.DONE -> Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)

                    UploadStatus.FAILED -> Icon(
                        Icons.Default.ErrorOutline,
                        null,
                        tint = MaterialTheme.colorScheme.error
                    )

                    UploadStatus.WAITING -> Icon(
                        Icons.Default.Schedule,
                        null,
                        Modifier.testTag("queue-waiting:${item.id}"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(item.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(item.status.label()),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (item.status == UploadStatus.FAILED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Text(
                        item.file.name,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!busy && item.status != UploadStatus.DONE) {
                    IconButton(onClick = { onRemove(item.id) }) {
                        Icon(Icons.Default.Close, stringResource(R.string.admin_remove_file))
                    }
                }
            }
            if (item.status == UploadStatus.UPLOADING && item.progress != null) {
                LinearProgressIndicator(progress = { item.progress }, modifier = Modifier.fillMaxWidth())
            }
            if (!busy && item.status == UploadStatus.WAITING) {
                OutlinedTextField(
                    item.title,
                    { onTitleChange(item.id, it) },
                    label = { Text(stringResource(R.string.admin_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    isError = AdminValidation.name(item.title) != null
                )
            }
            item.error?.let { error ->
                Text(
                    stringResource(error.message()),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (!busy && item.status == UploadStatus.FAILED) {
                if (item.error == AdminError.NETWORK) {
                    Text(
                        stringResource(R.string.admin_queue_network_hint),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                TextButton(onClick = { onRetry(item.id) }) { Text(stringResource(R.string.search_retry)) }
            }
        }
    }
}

private fun LazyListScope.reviewContent(
    uiState: AdminUploadUiState,
    reorderState: ReorderableLazyListState,
    onEditUpload: (Uuid?) -> Unit,
    onTitleChange: (Uuid, String) -> Unit,
    onDescriptionChange: (Uuid, String) -> Unit,
    onAddArtist: (ArtistSummary) -> Unit,
    onRemoveArtist: (Uuid) -> Unit,
    onMoveArtist: (Uuid, Int) -> Unit,
    onPickerQueryChange: (String) -> Unit,
    onLoadMoreArtists: () -> Unit,
    onMoveSong: (Uuid, Uuid) -> Unit,
    onSave: () -> Unit
) {
    val busy = uiState.busy
    val uploaded = uiState.queue.filter { it.uploadedId != null }.associateBy { requireNotNull(it.uploadedId) }
    val existing = uiState.release?.songs.orEmpty().associateBy { it.id }
    val ordered = uiState.reviewOrder.mapIndexedNotNull { index, id ->
        uploaded[id]?.let { AdminSong(it.title, index + 1, it.durationSeconds ?: 0, id) } ?: existing[id]
    }
    item {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(uiState.release?.release?.title.orEmpty(), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.admin_review_hint), style = MaterialTheme.typography.bodyMedium)
            Button(
                enabled = !busy && !reorderState.isAnyItemDragging,
                onClick = onSave,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(if (busy) R.string.admin_saving else R.string.admin_save))
            }
        }
    }
    uiState.queue.firstOrNull { it.id == uiState.editingUpload }?.let { editing ->
        item(key = "upload-editor") {
            UploadDetails(
                editing,
                uiState,
                onTitleChange,
                onDescriptionChange,
                onAddArtist,
                onRemoveArtist,
                onMoveArtist,
                onPickerQueryChange,
                onLoadMoreArtists
            )
        }
    }
    itemsIndexed(ordered, key = { _, song -> songKey(song.id) }) { index, song ->
        ReorderableItem(reorderState, key = songKey(song.id), enabled = !busy) { dragging ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ReorderSongRow(
                    song,
                    index + 1,
                    ordered.getOrNull(index - 1)?.id,
                    ordered.getOrNull(index + 1)?.id,
                    dragging,
                    !busy,
                    onMoveSong
                )
                val item = uploaded[song.id]
                if (item != null) {
                    val open = uiState.editingUpload == item.id
                    TextButton(
                        enabled = !busy,
                        modifier = Modifier.testTag("edit-upload:${item.id}"),
                        onClick = { onEditUpload(if (open) null else item.id) }
                    ) {
                        Icon(Icons.Default.Edit, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(if (open) R.string.admin_hide_details else R.string.admin_edit_details))
                    }
                } else {
                    Text(stringResource(R.string.admin_existing_song), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun UploadDetails(
    item: UploadQueueItem,
    uiState: AdminUploadUiState,
    onTitleChange: (Uuid, String) -> Unit,
    onDescriptionChange: (Uuid, String) -> Unit,
    onAddArtist: (ArtistSummary) -> Unit,
    onRemoveArtist: (Uuid) -> Unit,
    onMoveArtist: (Uuid, Int) -> Unit,
    onPickerQueryChange: (String) -> Unit,
    onLoadMoreArtists: () -> Unit
) {
    val busy = uiState.busy
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                item.title,
                { onTitleChange(item.id, it) },
                enabled = !busy,
                label = { Text(stringResource(R.string.admin_title)) },
                singleLine = true,
                isError = AdminValidation.name(item.title) != null,
                modifier = Modifier.fillMaxWidth().testTag("upload-title:${item.id}")
            )
            OutlinedTextField(
                item.description,
                { onDescriptionChange(item.id, it) },
                enabled = !busy,
                label = { Text(stringResource(R.string.admin_song_description)) },
                minLines = 2,
                maxLines = 5,
                isError = item.description.length > 4000,
                supportingText = { Text(stringResource(R.string.admin_character_limit, 4000)) },
                modifier = Modifier.fillMaxWidth().testTag("upload-description:${item.id}")
            )
            Text(
                stringResource(
                    R.string.admin_file_details,
                    item.file.name,
                    (item.durationSeconds ?: 0) / 60,
                    (item.durationSeconds ?: 0) % 60,
                    item.file.size?.div(1024)?.toString() ?: "—"
                ),
                style = MaterialTheme.typography.bodySmall
            )
            Text(stringResource(R.string.admin_artist_credits), style = MaterialTheme.typography.titleSmall)
            item.artists.forEachIndexed { index, artist ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${index + 1}. ${artist.name}", Modifier.weight(1f))
                    IconButton(enabled = !busy && index > 0, onClick = { onMoveArtist(artist.id, -1) }) {
                        Icon(Icons.Default.ArrowUpward, stringResource(R.string.admin_move_up))
                    }
                    IconButton(
                        enabled = !busy && index < item.artists.lastIndex,
                        onClick = { onMoveArtist(artist.id, 1) }
                    ) {
                        Icon(Icons.Default.ArrowDownward, stringResource(R.string.admin_move_down))
                    }
                    IconButton(enabled = !busy, onClick = { onRemoveArtist(artist.id) }) {
                        Icon(Icons.Default.Close, stringResource(R.string.admin_remove_artist))
                    }
                }
            }
            if (item.artists.isEmpty()) {
                Text(stringResource(R.string.admin_artists_required), color = MaterialTheme.colorScheme.error)
            }
            OutlinedTextField(
                uiState.pickerQuery,
                onPickerQueryChange,
                enabled = !busy,
                label = { Text(stringResource(R.string.admin_find_artist)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            uiState.pickerArtists.filterNot { candidate -> item.artists.any { it.id == candidate.id } }.forEach {
                TextButton(enabled = !busy && item.artists.size < 20, onClick = { onAddArtist(it) }) {
                    Icon(Icons.Default.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text(it.name)
                }
            }
            if (uiState.loadingPicker) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (uiState.morePickerArtists) {
                TextButton(enabled = !busy && !uiState.loadingPicker, onClick = onLoadMoreArtists) {
                    Text(stringResource(R.string.search_load_more))
                }
            }
        }
    }
}

private fun UploadStatus.label() = when (this) {
    UploadStatus.WAITING -> R.string.admin_queue_waiting
    UploadStatus.UPLOADING -> R.string.admin_queue_uploading
    UploadStatus.PROCESSING -> R.string.admin_queue_processing
    UploadStatus.DONE -> R.string.admin_queue_done
    UploadStatus.FAILED -> R.string.admin_queue_failed
}

@Preview(name = "Admin Upload Light", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Admin Upload Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AdminUploadScreenPreview() {
    val file = AdminFile(Uri.EMPTY, "01 Opening.flac", 24_000_000, "audio/flac")
    NhajcTheme(darkTheme = isSystemInDarkTheme()) {
        AdminUploadScreen(
            uiState = AdminUploadUiState(
                loading = false,
                queue = listOf(
                    UploadQueueItem(file = file, title = "Opening"),
                    UploadQueueItem(file = file, title = "Closing", status = UploadStatus.UPLOADING, progress = 0.4f)
                )
            ),
            onBack = {},
            onRetry = {},
            onPickFiles = {},
            onTitleChange = { _, _ -> },
            onRemoveQueued = {},
            onRetryQueued = {},
            onStartQueue = {},
            onReview = {},
            onEditUpload = {},
            onDescriptionChange = { _, _ -> },
            onAddArtist = {},
            onRemoveArtist = {},
            onMoveArtist = { _, _ -> },
            onPickerQueryChange = {},
            onLoadMoreArtists = {},
            onMoveSong = { _, _ -> },
            onSave = {},
            onDiscard = {},
            onKeepEditing = {}
        )
    }
}
