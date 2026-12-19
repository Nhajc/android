package com.nhajc.android.ui.admin.genres

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nhajc.android.R
import com.nhajc.android.data.model.AdminGenre
import com.nhajc.android.ui.admin.AdminDeleteDialog
import com.nhajc.android.ui.admin.AdminErrorMessage
import com.nhajc.android.ui.admin.AdminLoading
import com.nhajc.android.ui.admin.AdminSavedBanner
import com.nhajc.android.ui.admin.AdminScaffold
import com.nhajc.android.ui.admin.CatalogActionRow
import com.nhajc.android.ui.admin.MoreButton
import com.nhajc.android.ui.theme.NhajcTheme
import kotlin.uuid.Uuid

@Composable
fun AdminGenresScreen(
    saved: Boolean,
    onBack: () -> Unit,
    onNewGenre: () -> Unit,
    onEditGenre: (AdminGenre) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AdminGenresViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Covered entries leave composition, so this also reloads after returning from the form.
    LaunchedEffect(viewModel) { viewModel.load(saved) }
    BackHandler(enabled = uiState.busy) {}
    AdminGenresScreen(
        uiState = uiState,
        onBack = onBack,
        onNewGenre = onNewGenre,
        onEditGenre = onEditGenre,
        onQueryChange = viewModel::onQueryChange,
        onLoadMore = viewModel::loadMore,
        onRetry = viewModel::refresh,
        onDeleteRequest = viewModel::onDeleteRequest,
        onDelete = viewModel::delete,
        modifier = modifier
    )
}

@Composable
private fun AdminGenresScreen(
    uiState: AdminGenresUiState,
    onBack: () -> Unit,
    onNewGenre: () -> Unit,
    onEditGenre: (AdminGenre) -> Unit,
    onQueryChange: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onDeleteRequest: (AdminGenre?) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    LaunchedEffect(uiState.error) { if (uiState.error != null) listState.animateScrollToItem(0) }
    uiState.deletion?.let { genre ->
        AdminDeleteDialog(
            title = genre.name,
            message = R.string.manage_delete_genre,
            error = uiState.error,
            busy = uiState.busy,
            onConfirm = onDelete,
            onDismiss = { onDeleteRequest(null) }
        )
    }
    AdminScaffold(
        stringResource(R.string.admin_genres),
        onBack,
        modifier,
        backEnabled = !uiState.busy,
        listState = listState
    ) {
        if (uiState.saved) item { AdminSavedBanner() }
        uiState.error?.let { error -> item { AdminErrorMessage(error, if (uiState.busy) null else onRetry) } }
        item {
            OutlinedTextField(
                uiState.query,
                onQueryChange,
                label = { Text(stringResource(R.string.manage_search_genres)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }
        item {
            Button(onClick = onNewGenre, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.admin_add_genre))
            }
        }
        items(uiState.genres, key = { it.id.toString() }) { genre ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(genre.name)
                    CatalogActionRow(uiState.busy, { onEditGenre(genre) }, { onDeleteRequest(genre) })
                }
            }
        }
        if (uiState.loading) {
            item { AdminLoading() }
        } else if (uiState.genres.isEmpty() && uiState.error == null) {
            item { Text(stringResource(R.string.admin_no_genres)) }
        }
        if (uiState.hasNext) item { MoreButton(uiState.loading, onLoadMore) }
    }
}

@Preview(name = "Admin Genres Light", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Admin Genres Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AdminGenresScreenPreview() {
    NhajcTheme(darkTheme = isSystemInDarkTheme()) {
        AdminGenresScreen(
            uiState = AdminGenresUiState(
                genres = listOf(AdminGenre(Uuid.random(), "Pop"), AdminGenre(Uuid.random(), "Rock"))
            ),
            onBack = {},
            onNewGenre = {},
            onEditGenre = {},
            onQueryChange = {},
            onLoadMore = {},
            onRetry = {},
            onDeleteRequest = {},
            onDelete = {}
        )
    }
}
