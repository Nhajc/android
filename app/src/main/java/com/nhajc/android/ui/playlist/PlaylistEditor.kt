package com.nhajc.android.ui.playlist

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nhajc.android.R
import com.nhajc.android.data.model.AppError
import com.nhajc.android.data.model.PlaylistEdit
import com.nhajc.android.ui.common.CoverImage
import com.nhajc.android.ui.common.message
import kotlin.uuid.Uuid
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
internal fun PlaylistEditor(
    draft: PlaylistEdit?,
    loading: Boolean,
    saving: Boolean,
    editError: AppError?,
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
