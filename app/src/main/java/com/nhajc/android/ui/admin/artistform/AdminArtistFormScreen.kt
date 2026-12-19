package com.nhajc.android.ui.admin.artistform

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nhajc.android.R
import com.nhajc.android.data.model.ArtistDraft
import com.nhajc.android.ui.admin.AdminErrorMessage
import com.nhajc.android.ui.admin.AdminScaffold
import com.nhajc.android.ui.admin.AdminTextField
import com.nhajc.android.ui.admin.FileSelection
import com.nhajc.android.ui.admin.SaveButton
import com.nhajc.android.ui.theme.NhajcTheme
import kotlin.uuid.Uuid

@Composable
fun AdminArtistFormScreen(
    artistId: Uuid?,
    name: String,
    imageUrl: String?,
    onBack: () -> Unit,
    onSaved: (Uuid) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AdminArtistFormViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::onImageSelected)
    }
    LaunchedEffect(viewModel) { viewModel.start(artistId, name, imageUrl) }
    LaunchedEffect(uiState.savedId) { uiState.savedId?.let(onSaved) }
    BackHandler(enabled = uiState.busy) {}
    AdminArtistFormScreen(
        uiState = uiState,
        onBack = onBack,
        onNameChange = viewModel::onNameChange,
        onPickImage = { imagePicker.launch(arrayOf("image/jpeg", "image/png")) },
        onRemoveImage = viewModel::onImageRemoved,
        onSave = viewModel::save,
        modifier = modifier
    )
}

@Composable
private fun AdminArtistFormScreen(
    uiState: AdminArtistFormUiState,
    onBack: () -> Unit,
    onNameChange: (String) -> Unit,
    onPickImage: () -> Unit,
    onRemoveImage: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    LaunchedEffect(uiState.error) { if (uiState.error != null) listState.animateScrollToItem(0) }
    val title = stringResource(R.string.admin_add_artist)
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
                if (uiState.editing) {
                    AsyncImage(
                        uiState.currentImageUrl,
                        stringResource(R.string.manage_current_image),
                        Modifier.size(100.dp),
                        contentScale = ContentScale.Crop
                    )
                }
                AdminTextField(uiState.draft.name, R.string.admin_name, uiState.busy, 255, onNameChange)
                FileSelection(uiState.draft.image, true, uiState.busy, onPickImage, onRemoveImage)
                SaveButton(uiState.busy, onSave)
            }
        }
    }
}

@Preview(name = "Admin Artist Form Light", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Admin Artist Form Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AdminArtistFormScreenPreview() {
    NhajcTheme(darkTheme = isSystemInDarkTheme()) {
        AdminArtistFormScreen(
            uiState = AdminArtistFormUiState(draft = ArtistDraft("Artist One")),
            onBack = {},
            onNameChange = {},
            onPickImage = {},
            onRemoveImage = {},
            onSave = {}
        )
    }
}
