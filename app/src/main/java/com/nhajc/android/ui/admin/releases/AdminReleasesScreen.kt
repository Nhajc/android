package com.nhajc.android.ui.admin.releases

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
import com.nhajc.android.data.model.Release
import com.nhajc.android.data.model.ReleaseType
import com.nhajc.android.ui.admin.AdminErrorMessage
import com.nhajc.android.ui.admin.AdminListHeader
import com.nhajc.android.ui.admin.AdminLoading
import com.nhajc.android.ui.admin.AdminScaffold
import com.nhajc.android.ui.admin.AdminSearchField
import com.nhajc.android.ui.admin.MoreButton
import com.nhajc.android.ui.admin.ReleaseCard
import com.nhajc.android.ui.theme.NhajcTheme
import kotlin.uuid.Uuid
import kotlinx.datetime.LocalDate

@Composable
fun AdminReleasesScreen(
    onBack: () -> Unit,
    onOpenRelease: (Uuid) -> Unit,
    onNewRelease: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AdminReleasesViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Covered entries leave composition, so this also reloads after returning from a detail or form.
    LaunchedEffect(viewModel) { viewModel.refresh() }
    AdminReleasesScreen(
        uiState = uiState,
        onBack = onBack,
        onOpenRelease = onOpenRelease,
        onNewRelease = onNewRelease,
        onQueryChange = viewModel::onQueryChange,
        onLoadMore = viewModel::loadMore,
        onRetry = viewModel::refresh,
        modifier = modifier
    )
}

@Composable
private fun AdminReleasesScreen(
    uiState: AdminReleasesUiState,
    onBack: () -> Unit,
    onOpenRelease: (Uuid) -> Unit,
    onNewRelease: () -> Unit,
    onQueryChange: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    LaunchedEffect(uiState.error) { if (uiState.error != null) listState.animateScrollToItem(0) }
    AdminScaffold(stringResource(R.string.search_releases), onBack, modifier, listState = listState) {
        uiState.error?.let { error -> item { AdminErrorMessage(error, onRetry) } }
        item { AdminListHeader(uiState.releases.size, R.string.admin_add_release, onNewRelease) }
        item { AdminSearchField(uiState.query, R.string.admin_find_release, onQueryChange) }
        items(uiState.releases, key = { it.id.toString() }) { release ->
            ReleaseCard(release) { onOpenRelease(release.id) }
        }
        if (uiState.loading) {
            item { AdminLoading() }
        } else if (uiState.error == null && uiState.releases.isEmpty()) {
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

@Preview(name = "Admin Releases Light", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Admin Releases Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AdminReleasesScreenPreview() {
    NhajcTheme(darkTheme = isSystemInDarkTheme()) {
        AdminReleasesScreen(
            uiState = AdminReleasesUiState(
                releases = listOf(
                    Release(
                        id = Uuid.random(),
                        title = "First Album",
                        releaseType = ReleaseType.ALBUM,
                        releaseDate = LocalDate(2026, 1, 1),
                        coverUrl = null,
                        artists = listOf(ArtistSummary(Uuid.random(), "Artist One", null)),
                        songCount = 10,
                        isSaved = false
                    )
                )
            ),
            onBack = {},
            onOpenRelease = {},
            onNewRelease = {},
            onQueryChange = {},
            onLoadMore = {},
            onRetry = {}
        )
    }
}
