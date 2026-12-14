package com.nhajc.android.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nhajc.android.R
import com.nhajc.android.data.model.AdminUiState
import com.nhajc.android.data.model.CatalogDeletion

@Composable
internal fun CatalogActionRow(busy: Boolean, edit: () -> Unit, delete: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = edit, enabled = !busy) { Text(stringResource(R.string.manage_edit)) }
        TextButton(onClick = delete, enabled = !busy) { Text(stringResource(R.string.manage_delete)) }
    }
}

@Composable
internal fun CatalogDialogs(state: AdminUiState, onEvent: (AdminEvent) -> Unit) {
    state.editingSong?.let { song ->
        AlertDialog(
            onDismissRequest = { if (!state.busy) onEvent(AdminEvent.EditSong(null)) },
            title = { Text(stringResource(R.string.manage_edit_title, song.title)) },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        state.songTitle,
                        { onEvent(AdminEvent.SongTitle(it)) },
                        label = { Text(stringResource(R.string.admin_title)) },
                        enabled = !state.busy,
                        isError = state.songTitle.trim().length !in 1..255,
                        singleLine = true
                    )
                    OutlinedTextField(
                        state.songDescription,
                        { onEvent(AdminEvent.SongDescription(it)) },
                        label = { Text(stringResource(R.string.manage_description)) },
                        enabled = !state.busy,
                        isError = state.songDescription.length > 4000
                    )
                    state.songArtists.forEachIndexed { index, artist ->
                        val upLabel = stringResource(R.string.manage_move_up, artist.name)
                        val downLabel = stringResource(R.string.manage_move_down, artist.name)
                        val removeLabel = stringResource(R.string.manage_remove_item, artist.name)
                        Row {
                            Text(artist.name, Modifier.weight(1f))
                            TextButton(
                                modifier = Modifier.semantics { contentDescription = upLabel },
                                enabled = !state.busy && index > 0,
                                onClick = { onEvent(AdminEvent.SongArtist(artist, offset = -1)) }
                            ) { Text("↑") }
                            TextButton(
                                modifier = Modifier.semantics { contentDescription = downLabel },
                                enabled = !state.busy && index < state.songArtists.lastIndex,
                                onClick = { onEvent(AdminEvent.SongArtist(artist, offset = 1)) }
                            ) { Text("↓") }
                            TextButton(
                                modifier = Modifier.semantics { contentDescription = removeLabel },
                                enabled = !state.busy,
                                onClick = { onEvent(AdminEvent.SongArtist(artist, remove = true)) }
                            ) { Text("×") }
                        }
                    }
                    OutlinedTextField(
                        state.pickerQuery,
                        { onEvent(AdminEvent.Query(it, true)) },
                        label = { Text(stringResource(R.string.admin_find_artist)) },
                        enabled = !state.busy
                    )
                    state.pickerArtists.filterNot { candidate ->
                        state.songArtists.any { it.id == candidate.id }
                    }.forEach { artist ->
                        TextButton(
                            enabled = !state.busy && state.songArtists.size < 20,
                            onClick = { onEvent(AdminEvent.SongArtist(artist)) }
                        ) { Text("+ ${artist.name}") }
                    }
                    if (state.morePickerArtists) {
                        TextButton(
                            enabled = !state.loadingPicker,
                            onClick = {
                                onEvent(AdminEvent.MoreArtists)
                            }
                        ) { Text(stringResource(R.string.search_load_more)) }
                    }
                    state.error?.let { Text(stringResource(it.message()), color = MaterialTheme.colorScheme.error) }
                    TextButton(enabled = !state.busy, onClick = {
                        onEvent(AdminEvent.Delete(CatalogDeletion("song", song.id, song.title)))
                    }) { Text(stringResource(R.string.manage_delete)) }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !state.busy && state.songTitle.trim().length in 1..255 &&
                        state.songDescription.length <= 4000 && state.songArtists.size in 1..20,
                    onClick = { onEvent(AdminEvent.SaveSong) }
                ) { Text(stringResource(R.string.manage_save)) }
            },
            dismissButton = {
                TextButton(enabled = !state.busy, onClick = { onEvent(AdminEvent.EditSong(null)) }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
    state.deletion?.let { target ->
        val message = when (target.kind) {
            "release" -> R.string.manage_delete_release
            "song" -> R.string.manage_delete_song
            "genre" -> R.string.manage_delete_genre
            "avatar" -> R.string.manage_delete_avatar
            else -> R.string.manage_delete_artist
        }
        AlertDialog(
            onDismissRequest = { if (!state.busy) onEvent(AdminEvent.Delete(null)) },
            title = { Text(stringResource(R.string.manage_delete_title, target.title)) },
            text = {
                Column {
                    Text(stringResource(message))
                    state.error?.let {
                        Text(stringResource(it.message()), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !state.busy, onClick = { onEvent(AdminEvent.ConfirmDelete) }) {
                    Text(stringResource(R.string.manage_delete))
                }
            },
            dismissButton = {
                TextButton(enabled = !state.busy, onClick = { onEvent(AdminEvent.Delete(null)) }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
