package com.nhajc.android.ui.playlist

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nhajc.android.R
import com.nhajc.android.data.model.AppError
import com.nhajc.android.data.model.PlaylistEdit
import com.nhajc.android.ui.common.message

@Composable
internal fun EditPlaylistDialog(
    title: String,
    isPrivate: Boolean,
    isSaving: Boolean,
    error: AppError?,
    onTitleChange: (String) -> Unit,
    onPrivacyChange: (Boolean) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    draft: PlaylistEdit? = null,
    loading: Boolean = false,
    advanced: Boolean = false,
    onImage: (android.net.Uri?) -> Unit = {},
    onRemove: (kotlin.uuid.Uuid) -> Unit = {},
    onMove: (kotlin.uuid.Uuid, kotlin.uuid.Uuid) -> Unit = { _, _ -> },
    onReload: () -> Unit = {}
) {
    val isTitleValid = title.trim().length in 1..255
    val privacyLabel = stringResource(R.string.private_playlist)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri !=
            null
        ) {
            onImage(uri)
        }
    }
    val threshold = with(LocalDensity.current) { 60.dp.toPx() }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(stringResource(R.string.edit_playlist)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (advanced) {
                    Row {
                        AsyncImage(
                            draft?.image ?: draft?.coverUrl,
                            stringResource(R.string.manage_current_image),
                            Modifier.size(64.dp)
                        )
                        TextButton(enabled = !isSaving && !loading, onClick = {
                            picker.launch(arrayOf("image/jpeg", "image/png"))
                        }) {
                            Text(stringResource(R.string.admin_choose_image))
                        }
                    }
                    if (loading) CircularProgressIndicator()
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = onTitleChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.playlist_name)) },
                    singleLine = true,
                    enabled = !isSaving,
                    isError = !isTitleValid,
                    supportingText = { Text(stringResource(R.string.playlist_title_rules)) }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.private_playlist))
                        Text(
                            text = stringResource(
                                if (isPrivate) {
                                    R.string.playlist_private_description
                                } else {
                                    R.string.playlist_public_description
                                }
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isPrivate,
                        onCheckedChange = onPrivacyChange,
                        modifier = Modifier.semantics { contentDescription = privacyLabel },
                        enabled = !isSaving
                    )
                }

                if (error != null) {
                    Text(stringResource(error.message()), color = MaterialTheme.colorScheme.error)
                    if (advanced) {
                        TextButton(enabled = !isSaving && !loading, onClick = onReload) {
                            Text(stringResource(R.string.playlist_reload_editor))
                        }
                    }
                }
                if (advanced && draft != null) {
                    Text(stringResource(R.string.playlist_edit_songs))
                    LazyColumn(Modifier.heightIn(max = 230.dp)) {
                        itemsIndexed(draft.songs, key = { _, song -> song.id.toString() }) { index, song ->
                            val upLabel = stringResource(R.string.manage_move_up, song.title)
                            val downLabel = stringResource(R.string.manage_move_down, song.title)
                            val removeLabel = stringResource(R.string.manage_remove_item, song.title)
                            val step by rememberUpdatedState<(Int) -> Unit> { offset ->
                                draft.songs.getOrNull(index + offset)?.let { onMove(song.id, it.id) }
                            }
                            Row(
                                Modifier.fillMaxWidth().pointerInput(song.id, isSaving) {
                                    var delta = 0f
                                    detectDragGesturesAfterLongPress(onDragStart = {
                                        delta = 0f
                                    }, onDrag = { change, amount ->
                                        if (!isSaving) {
                                            change.consume()
                                            delta += amount.y
                                            if (delta > threshold) {
                                                step(1)
                                                delta = 0f
                                            }
                                            if (delta < -threshold) {
                                                step(-1)
                                                delta = 0f
                                            }
                                        }
                                    })
                                },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(song.title, Modifier.weight(1f), maxLines = 2)
                                IconButton(
                                    modifier = Modifier.semantics { contentDescription = upLabel },
                                    enabled = !isSaving && index > 0,
                                    onClick = { step(-1) }
                                ) { Text("↑") }
                                IconButton(
                                    modifier = Modifier.semantics { contentDescription = downLabel },
                                    enabled = !isSaving && index < draft.songs.lastIndex,
                                    onClick = {
                                        step(1)
                                    }
                                ) { Text("↓") }
                                IconButton(
                                    modifier = Modifier.semantics { contentDescription = removeLabel },
                                    enabled = !isSaving,
                                    onClick = { onRemove(song.id) }
                                ) { Text("×") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onSave,
                enabled =
                    isTitleValid && !isSaving && (!advanced || (!loading && draft != null))
            ) {
                Text(stringResource(if (isSaving) R.string.playlist_saving_changes else R.string.playlist_save_changes))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
