package com.nhajc.android.ui.admin.artists

import android.content.res.Configuration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import com.nhajc.android.data.model.ArtistSummary
import com.nhajc.android.ui.admin.AdminErrorMessage
import com.nhajc.android.ui.admin.AdminListHeader
import com.nhajc.android.ui.admin.AdminLoading
import com.nhajc.android.ui.admin.AdminScaffold
import com.nhajc.android.ui.admin.AdminSearchField
import com.nhajc.android.ui.admin.CatalogCard
import com.nhajc.android.ui.admin.MoreButton
import com.nhajc.android.ui.theme.NhajcTheme
import kotlin.uuid.Uuid

@Composable
fun AdminArtistsScreen(
    onBack: () -> Unit,
    onOpenArtist: (Uuid) -> Unit,
    onNewArtist: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AdminArtistsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Covered entries leave composition, so this also reloads after returning from a detail or form.
    LaunchedEffect(viewModel) { viewModel.refresh() }
    AdminArtistsScreen(
        uiState = uiState,
        onBack = onBack,
        onOpenArtist = onOpenArtist,
        onNewArtist = onNewArtist,
        onQueryChange = viewModel::onQueryChange,
        onLoadMore = viewModel::loadMore,
        onRetry = viewModel::refresh,
        modifier = modifier
    )
}

@Composable
private fun AdminArtistsScreen(
    uiState: AdminArtistsUiState,
    onBack: () -> Unit,
    onOpenArtist: (Uuid) -> Unit,
    onNewArtist: () -> Unit,
    onQueryChange: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    LaunchedEffect(uiState.error) { if (uiState.error != null) listState.animateScrollToItem(0) }
    AdminScaffold(stringResource(R.string.search_artists), onBack, modifier, listState = listState) {
        uiState.error?.let { error -> item { AdminErrorMessage(error, onRetry) } }
        item { AdminListHeader(uiState.artists.size, R.string.admin_add_artist, onNewArtist) }
        item { AdminSearchField(uiState.query, R.string.admin_find_artist, onQueryChange) }
        items(uiState.artists, key = { it.id.toString() }) { artist ->
            CatalogCard(artist.name, null, artist.avatarUrl, artist = true) { onOpenArtist(artist.id) }
        }
        if (uiState.loading) {
            item { AdminLoading() }
        } else if (uiState.error == null && uiState.artists.isEmpty()) {
            item {
                Text(
                    stringResource(
                        if (uiState.query.isBlank()) R.string.admin_catalog_empty else R.string.search_empty_title
                    )
                )
            }
        }
        if (uiState.hasNext) item { MoreButton(uiState.loading, onLoadMore) }
    }
}

@Preview(name = "Admin Artists Light", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Admin Artists Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AdminArtistsScreenPreview() {
    NhajcTheme(darkTheme = isSystemInDarkTheme()) {
        AdminArtistsScreen(
            uiState = AdminArtistsUiState(
                artists = listOf(
                    ArtistSummary(Uuid.random(), "Artist One", null),
                    ArtistSummary(Uuid.random(), "Artist Two", null)
                ),
                hasNext = true
            ),
            onBack = {},
            onOpenArtist = {},
            onNewArtist = {},
            onQueryChange = {},
            onLoadMore = {},
            onRetry = {}
        )
    }
}
