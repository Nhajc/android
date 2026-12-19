package com.nhajc.android.ui.admin.genreform

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.rememberLazyListState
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
import com.nhajc.android.ui.admin.AdminErrorMessage
import com.nhajc.android.ui.admin.AdminScaffold
import com.nhajc.android.ui.admin.AdminTextField
import com.nhajc.android.ui.admin.SaveButton
import com.nhajc.android.ui.theme.NhajcTheme
import kotlin.uuid.Uuid

@Composable
fun AdminGenreFormScreen(
    genreId: Uuid?,
    name: String,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AdminGenreFormViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.start(genreId, name) }
    LaunchedEffect(uiState.saved) { if (uiState.saved) onSaved() }
    BackHandler(enabled = uiState.busy) {}
    AdminGenreFormScreen(
        uiState = uiState,
        onBack = onBack,
        onNameChange = viewModel::onNameChange,
        onSave = viewModel::save,
        modifier = modifier
    )
}

@Composable
private fun AdminGenreFormScreen(
    uiState: AdminGenreFormUiState,
    onBack: () -> Unit,
    onNameChange: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    LaunchedEffect(uiState.error) { if (uiState.error != null) listState.animateScrollToItem(0) }
    val title = stringResource(R.string.admin_add_genre)
    AdminScaffold(
        if (uiState.editing) stringResource(R.string.manage_edit_title, title) else title,
        onBack,
        modifier,
        backEnabled = !uiState.busy,
        listState = listState
    ) {
        uiState.error?.let { error -> item { AdminErrorMessage(error, null) } }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AdminTextField(uiState.name, R.string.admin_name, uiState.busy, 100, onNameChange)
                SaveButton(uiState.busy, onSave)
            }
        }
    }
}

@Preview(name = "Admin Genre Form Light", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Admin Genre Form Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AdminGenreFormScreenPreview() {
    NhajcTheme(darkTheme = isSystemInDarkTheme()) {
        AdminGenreFormScreen(
            uiState = AdminGenreFormUiState(name = "Pop"),
            onBack = {},
            onNameChange = {},
            onSave = {}
        )
    }
}
