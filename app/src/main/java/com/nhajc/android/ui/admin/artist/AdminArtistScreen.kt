package com.nhajc.android.ui.admin.artist

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nhajc.android.R
import com.nhajc.android.data.model.Artist
import com.nhajc.android.ui.admin.AdminDeleteDialog
import com.nhajc.android.ui.admin.AdminErrorMessage
import com.nhajc.android.ui.admin.AdminLoading
import com.nhajc.android.ui.admin.AdminSavedBanner
import com.nhajc.android.ui.admin.AdminScaffold
import com.nhajc.android.ui.admin.CatalogActionRow
import com.nhajc.android.ui.admin.CatalogCard
import com.nhajc.android.ui.admin.ReleaseCard
import com.nhajc.android.ui.theme.NhajcTheme
import kotlin.uuid.Uuid

@Composable
fun AdminArtistScreen(
    artistId: Uuid,
    saved: Boolean,
    onBack: () -> Unit,
    onEdit: (Artist) -> Unit,
    onOpenRelease: (Uuid) -> Unit,
    onDeleted: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AdminArtistViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Covered entries leave composition, so this also reloads after returning from a release or form.
    LaunchedEffect(artistId, viewModel) { viewModel.load(artistId, saved) }
    LaunchedEffect(uiState.deleted) { if (uiState.deleted) onDeleted() }
    BackHandler(enabled = uiState.busy) {}
    AdminArtistScreen(
        uiState = uiState,
        onBack = onBack,
        onEdit = onEdit,
        onOpenRelease = onOpenRelease,
        onRetry = viewModel::refresh,
        onDeleteRequest = viewModel::onDeleteRequest,
        onDelete = viewModel::delete,
        modifier = modifier
    )
}

@Composable
private fun AdminArtistScreen(
    uiState: AdminArtistUiState,
    onBack: () -> Unit,
    onEdit: (Artist) -> Unit,
    onOpenRelease: (Uuid) -> Unit,
    onRetry: () -> Unit,
    onDeleteRequest: (Boolean) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    LaunchedEffect(uiState.error) { if (uiState.error != null) listState.animateScrollToItem(0) }
    val artist = uiState.artist
    if (uiState.confirmDelete && artist != null) {
        AdminDeleteDialog(
            title = artist.name,
            message = R.string.manage_delete_artist,
            error = uiState.error,
            busy = uiState.busy,
            onConfirm = onDelete,
            onDismiss = { onDeleteRequest(false) }
        )
    }
    AdminScaffold(
        stringResource(R.string.search_artists),
        onBack,
        modifier,
        backEnabled = !uiState.busy,
        listState = listState
    ) {
        if (uiState.saved) item { AdminSavedBanner() }
        uiState.error?.let { error -> item { AdminErrorMessage(error, if (uiState.busy) null else onRetry) } }
        if (uiState.loading) {
            item { AdminLoading() }
        } else if (artist != null) {
            item {
                CatalogCard(artist.name, null, artist.avatarUrl, artist = true)
                CatalogActionRow(uiState.busy, { onEdit(artist) }, { onDeleteRequest(true) })
            }
            item {
                Text(
                    stringResource(R.string.search_releases),
                    style = MaterialTheme.typography.titleMedium
                )
            }
            if (artist.releases.isEmpty()) {
                item { Text(stringResource(R.string.admin_no_releases)) }
            }
            items(artist.releases, key = { it.id.toString() }) { release ->
                ReleaseCard(release) { onOpenRelease(release.id) }
            }
        }
    }
}

@Preview(name = "Admin Artist Light", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Admin Artist Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AdminArtistScreenPreview() {
    NhajcTheme(darkTheme = isSystemInDarkTheme()) {
        AdminArtistScreen(
            uiState = AdminArtistUiState(
                artist = Artist(Uuid.random(), "Artist One", null, isFollowed = false, releases = emptyList()),
                loading = false,
                saved = true
            ),
            onBack = {},
            onEdit = {},
            onOpenRelease = {},
            onRetry = {},
            onDeleteRequest = {},
            onDelete = {}
        )
    }
}
