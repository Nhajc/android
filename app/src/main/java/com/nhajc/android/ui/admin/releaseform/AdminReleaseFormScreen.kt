package com.nhajc.android.ui.admin.releaseform

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nhajc.android.R
import com.nhajc.android.data.model.AdminGenre
import com.nhajc.android.data.model.ArtistSummary
import com.nhajc.android.data.model.ReleaseDraft
import com.nhajc.android.data.model.ReleaseType
import com.nhajc.android.ui.admin.AdminErrorMessage
import com.nhajc.android.ui.admin.AdminLoading
import com.nhajc.android.ui.admin.AdminScaffold
import com.nhajc.android.ui.admin.AdminTextField
import com.nhajc.android.ui.admin.FileSelection
import com.nhajc.android.ui.admin.MoreButton
import com.nhajc.android.ui.admin.SaveButton
import com.nhajc.android.ui.admin.label
import com.nhajc.android.ui.theme.NhajcTheme
import kotlin.uuid.Uuid

@Composable
fun AdminReleaseFormScreen(
    releaseId: Uuid?,
    onBack: () -> Unit,
    onSaved: (Uuid) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AdminReleaseFormViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::onImageSelected)
    }
    LaunchedEffect(viewModel) { viewModel.start(releaseId) }
    LaunchedEffect(uiState.savedId) { uiState.savedId?.let(onSaved) }
    BackHandler(enabled = uiState.busy) {}
    AdminReleaseFormScreen(
        uiState = uiState,
        onBack = onBack,
        onTitleChange = viewModel::onTitleChange,
        onTypeChange = viewModel::onTypeChange,
        onDateChange = viewModel::onDateChange,
        onMoveArtist = viewModel::onMoveArtist,
        onRemoveArtist = viewModel::onRemoveArtist,
        onPickerQueryChange = viewModel::onPickerQueryChange,
        onAddArtist = viewModel::onAddArtist,
        onLoadMoreArtists = viewModel::loadMoreArtists,
        onToggleGenre = viewModel::onToggleGenre,
        onLoadMoreGenres = viewModel::loadMoreGenres,
        onPickImage = { imagePicker.launch(arrayOf("image/jpeg", "image/png")) },
        onRemoveImage = viewModel::onImageRemoved,
        onSave = viewModel::save,
        onRetry = viewModel::retry,
        modifier = modifier
    )
}

@Composable
private fun AdminReleaseFormScreen(
    uiState: AdminReleaseFormUiState,
    onBack: () -> Unit,
    onTitleChange: (String) -> Unit,
    onTypeChange: (ReleaseType) -> Unit,
    onDateChange: (String) -> Unit,
    onMoveArtist: (Uuid, Int) -> Unit,
    onRemoveArtist: (Uuid) -> Unit,
    onPickerQueryChange: (String) -> Unit,
    onAddArtist: (ArtistSummary) -> Unit,
    onLoadMoreArtists: () -> Unit,
    onToggleGenre: (Uuid) -> Unit,
    onLoadMoreGenres: () -> Unit,
    onPickImage: () -> Unit,
    onRemoveImage: () -> Unit,
    onSave: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val draft = uiState.draft
    val busy = uiState.busy
    val listState = rememberLazyListState()
    LaunchedEffect(uiState.error) { if (uiState.error != null) listState.animateScrollToItem(0) }
    val title = stringResource(R.string.admin_add_release)
    AdminScaffold(
        if (uiState.editing) stringResource(R.string.manage_edit_title, title) else title,
        onBack,
        modifier,
        backEnabled = !uiState.busy,
        listState = listState
    ) {
        uiState.error?.let { error ->
            item { AdminErrorMessage(error, if (uiState.busy) null else onRetry) }
        }
        if (uiState.loadingRelease) {
            item { AdminLoading() }
        } else {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (uiState.editing) {
                        AsyncImage(
                            uiState.currentCoverUrl,
                            stringResource(R.string.manage_current_image),
                            Modifier.size(100.dp),
                            contentScale = ContentScale.Crop
                        )
                    }
                    AdminTextField(draft.title, R.string.admin_title, busy, 255, onTitleChange)
                    Text(stringResource(R.string.admin_release_type), fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReleaseType.entries.filter { it != ReleaseType.UNKNOWN }.forEach { type ->
                            FilterChip(
                                selected = draft.type == type,
                                enabled = !busy,
                                onClick = { onTypeChange(type) },
                                label = { Text(stringResource(type.label())) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = draft.date,
                        onValueChange = onDateChange,
                        enabled = !busy,
                        label = { Text(stringResource(R.string.admin_release_date)) },
                        placeholder = { Text(stringResource(R.string.admin_date_format)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(stringResource(R.string.admin_artist_credits), fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.admin_credit_order), style = MaterialTheme.typography.bodySmall)
                    draft.artists.forEachIndexed { index, artist ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${index + 1}. ${artist.name}", Modifier.weight(1f))
                            IconButton(enabled = !busy && index > 0, onClick = { onMoveArtist(artist.id, -1) }) {
                                Icon(Icons.Default.ArrowUpward, stringResource(R.string.admin_move_up))
                            }
                            IconButton(
                                enabled = !busy && index < draft.artists.lastIndex,
                                onClick = { onMoveArtist(artist.id, 1) }
                            ) {
                                Icon(Icons.Default.ArrowDownward, stringResource(R.string.admin_move_down))
                            }
                            IconButton(enabled = !busy, onClick = { onRemoveArtist(artist.id) }) {
                                Icon(Icons.Default.Close, stringResource(R.string.admin_remove_artist))
                            }
                        }
                    }
                    OutlinedTextField(
                        uiState.pickerQuery,
                        onPickerQueryChange,
                        label = { Text(stringResource(R.string.admin_find_artist)) },
                        singleLine = true,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val candidates = uiState.pickerArtists.filterNot { candidate ->
                        draft.artists.any { it.id == candidate.id }
                    }
                    candidates.forEach { artist ->
                        OutlinedButton(
                            onClick = { onAddArtist(artist) },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Add, null)
                            Spacer(Modifier.width(8.dp))
                            Text(artist.name)
                        }
                    }
                    if (uiState.loadingPicker) {
                        AdminLoading()
                    } else if (uiState.pickerQuery.isNotBlank() && uiState.pickerArtists.isEmpty()) {
                        Text(stringResource(R.string.search_empty_title))
                    }
                    if (uiState.morePickerArtists) {
                        MoreButton(uiState.loadingPicker || busy, onLoadMoreArtists)
                    }
                    Text(stringResource(R.string.admin_genres_optional), fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        uiState.genres.forEach { genre ->
                            FilterChip(
                                selected = genre.id in draft.genreIds,
                                enabled = !busy,
                                onClick = { onToggleGenre(genre.id) },
                                label = { Text(genre.name) }
                            )
                        }
                    }
                    if (uiState.loadingGenres) {
                        AdminLoading()
                    } else if (uiState.genres.isEmpty()) {
                        Text(stringResource(R.string.admin_no_genres))
                    }
                    if (uiState.moreGenres) {
                        MoreButton(uiState.loadingGenres || busy, onLoadMoreGenres)
                    }
                    FileSelection(draft.image, true, busy, onPickImage, onRemoveImage)
                    SaveButton(busy, onSave)
                }
            }
        }
    }
}

@Preview(name = "Admin Release Form Light", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Admin Release Form Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AdminReleaseFormScreenPreview() {
    val artist = ArtistSummary(Uuid.random(), "Artist One", null)
    val genre = AdminGenre(Uuid.random(), "Pop")
    NhajcTheme(darkTheme = isSystemInDarkTheme()) {
        AdminReleaseFormScreen(
            uiState = AdminReleaseFormUiState(
                draft = ReleaseDraft("First Album", date = "2026-01-01", artists = listOf(artist)),
                genres = listOf(genre)
            ),
            onBack = {},
            onTitleChange = {},
            onTypeChange = {},
            onDateChange = {},
            onMoveArtist = { _, _ -> },
            onRemoveArtist = {},
            onPickerQueryChange = {},
            onAddArtist = {},
            onLoadMoreArtists = {},
            onToggleGenre = {},
            onLoadMoreGenres = {},
            onPickImage = {},
            onRemoveImage = {},
            onSave = {},
            onRetry = {}
        )
    }
}
