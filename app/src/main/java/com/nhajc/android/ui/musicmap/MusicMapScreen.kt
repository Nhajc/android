package com.nhajc.android.ui.musicmap

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.nhajc.android.R
import com.nhajc.android.data.model.AppError
import com.nhajc.android.data.model.MusicMapCandidate
import com.nhajc.android.data.repository.searchText
import com.nhajc.android.ui.common.CoverImage
import com.nhajc.android.ui.common.message
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicMapRoute(
    onBack: () -> Unit,
    onArtist: (Uuid) -> Unit,
    onPlaylist: (Uuid) -> Unit,
    onRelease: (Uuid) -> Unit,
    viewModel: MusicMapViewModel = hiltViewModel(),
    initialRegion: String = "VN"
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current
    var credits by remember { mutableStateOf(false) }
    LaunchedEffect(initialRegion) { viewModel.initializeRegion(initialRegion) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.refresh()
            while (isActive) {
                delay(60_000)
                viewModel.refresh()
            }
        }
    }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.music_map_title)) },
            navigationIcon = {
                IconButton(onClick = onBack, enabled = !state.busy) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
                }
            },
            actions = {
                IconButton(onClick = { viewModel.preferences(true) }, enabled = !state.busy) {
                    Icon(Icons.Outlined.Settings, stringResource(R.string.music_map_contribution))
                }
                IconButton(onClick = viewModel::refresh, enabled = !state.busy && !state.loading) {
                    Icon(Icons.Outlined.Refresh, stringResource(R.string.music_map_refresh))
                }
            }
        )
    }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).testTag("music-map-feed"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(stringResource(R.string.music_map_intro), style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.days == 7,
                        enabled = !state.busy,
                        onClick = { viewModel.period(7) },
                        label = { Text(stringResource(R.string.music_map_seven)) }
                    )
                    FilterChip(
                        selected = state.days == 30,
                        enabled = !state.busy,
                        onClick = { viewModel.period(30) },
                        label = { Text(stringResource(R.string.music_map_thirty)) }
                    )
                    FilterChip(
                        selected = state.listMode,
                        onClick = { viewModel.listMode(!state.listMode) },
                        label = {
                            Text(
                                stringResource(
                                    if (state.listMode) R.string.music_map_show_map else R.string.music_map_show_list
                                )
                            )
                        }
                    )
                }
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::query,
                    modifier = Modifier.fillMaxWidth().testTag("music-map-region-search"),
                    singleLine = true,
                    label = { Text(stringResource(R.string.music_map_find_region)) }
                )
            }
            item {
                if (state.listMode || state.query.isNotBlank()) {
                    val query = searchText(state.query)
                    val regions = state.regions.filter { query.isBlank() || searchText(it.name).contains(query) }
                    LazyColumn(Modifier.fillMaxWidth().height(240.dp)) {
                        items(regions, key = { it.code }) { region ->
                            ListItem(
                                headlineContent = { Text(region.name) },
                                supportingContent = { Text(region.code) },
                                modifier = Modifier.clickable(enabled = !state.busy) {
                                    viewModel.select(region.code)
                                    viewModel.query("")
                                }
                            )
                        }
                    }
                    if (regions.isEmpty()) Text(stringResource(R.string.music_map_no_regions))
                } else if (state.regions.isNotEmpty()) {
                    VietnamMap(
                        state.regions,
                        state.overview?.regions.orEmpty(),
                        state.selected,
                        viewModel::select,
                        Modifier.fillMaxWidth().height(340.dp)
                    )
                }
                TextButton(enabled = !state.busy, onClick = { viewModel.select("VN") }) {
                    Text(stringResource(R.string.music_map_all_vietnam))
                }
                Text(stringResource(R.string.music_map_legend), style = MaterialTheme.typography.labelSmall)
            }
            if (state.loading || state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            state.error?.let { error ->
                item {
                    Text(
                        stringResource(
                            if (error ==
                                AppError.CONFLICT
                            ) {
                                R.string.music_map_conflict
                            } else {
                                error.message()
                            }
                        ),
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(enabled = !state.busy && !state.loading, onClick = viewModel::refresh) {
                        Text(stringResource(R.string.try_again))
                    }
                }
            }
            item {
                val title = state.detail?.region?.name ?: state.regions.firstOrNull { it.code == state.selected }?.name
                    ?: stringResource(R.string.music_map_all_vietnam)
                Text(title, style = MaterialTheme.typography.headlineSmall)
                state.detail?.let { detail ->
                    val timestamp = detail.asOf?.toString()?.replace('T', ' ')?.take(16)
                    if (timestamp != null) {
                        Text(
                            stringResource(R.string.music_map_updated, timestamp),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    if (detail.cached || detail.stale) {
                        Text(
                            stringResource(R.string.music_map_cached),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                if (state.preferences?.usable(Clock.System.now()) != true) {
                    TextButton(enabled = !state.busy, onClick = { viewModel.preferences(true) }) {
                        Text(stringResource(R.string.music_map_help_contribute))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val labels =
                        listOf(R.string.music_map_top, R.string.music_map_artists, R.string.music_map_playlists)
                    labels.forEachIndexed { index, label ->
                        FilterChip(
                            selected = state.tab == index,
                            onClick = { viewModel.tab(index) },
                            label = { Text(stringResource(label)) }
                        )
                    }
                }
                if (state.isAdmin && state.selected != "VN") {
                    TextButton(
                        enabled = !state.busy,
                        onClick = { viewModel.tab(if (state.tab == 3) 0 else 3) }
                    ) {
                        Text(stringResource(R.string.music_map_manage))
                    }
                }
            }
            val detail = state.detail
            when (state.tab) {
                0 -> {
                    if (detail?.songs.isNullOrEmpty() && !state.loading) {
                        item {
                            Text(stringResource(R.string.music_map_insufficient))
                        }
                    }
                    itemsIndexed(detail?.songs.orEmpty(), key = { _, song -> song.id.toString() }) { index, song ->
                        ListItem(
                            headlineContent = { Text("${index + 1}. ${song.title}") },
                            supportingContent = { Text(song.artists.joinToString(", ") { it.name }) },
                            leadingContent = {
                                CoverImage(song.coverUrl, Icons.Outlined.MusicNote, Modifier.size(48.dp))
                            },
                            trailingContent = {
                                TextButton(onClick = { onRelease(song.releaseId) }) {
                                    Text(stringResource(R.string.music_map_release))
                                }
                            },
                            modifier = Modifier.clickable { viewModel.play(index) }
                        )
                    }
                }

                1 -> {
                    if (detail?.artists.isNullOrEmpty()) item { Text(stringResource(R.string.music_map_no_artists)) }
                    items(detail?.artists.orEmpty(), key = { it.linkId.toString() }) { link ->
                        ListItem(
                            headlineContent = { Text(link.artist.name) },
                            supportingContent = {
                                Column {
                                    Text(
                                        stringResource(
                                            if (link.kind ==
                                                "ORIGIN"
                                            ) {
                                                R.string.music_map_origin
                                            } else {
                                                R.string.music_map_base
                                            }
                                        )
                                    )
                                    Text(link.note, style = MaterialTheme.typography.bodySmall)
                                }
                            },
                            leadingContent = {
                                CoverImage(link.artist.avatarUrl, Icons.Outlined.Person, Modifier.size(48.dp))
                            },
                            modifier = Modifier.clickable { onArtist(link.artist.id) }
                        )
                    }
                }

                2 -> {
                    if (detail?.playlists.isNullOrEmpty()) {
                        item {
                            Text(stringResource(R.string.music_map_no_playlists))
                        }
                    }
                    items(detail?.playlists.orEmpty(), key = { it.id.toString() }) { playlist ->
                        ListItem(
                            headlineContent = {
                                Text(playlist.title)
                            },
                            supportingContent = { Text(playlist.owner) },
                            leadingContent = {
                                CoverImage(playlist.coverUrl, Icons.Outlined.Album, Modifier.size(48.dp))
                            },
                            modifier = Modifier.clickable { onPlaylist(playlist.id) }
                        )
                    }
                }

                3 -> if (state.isAdmin && state.selected != "VN") {
                    item {
                        Text(stringResource(R.string.music_map_admin_help))
                        Row {
                            FilterChip(
                                selected = state.candidateType == "artist",
                                enabled = !state.busy,
                                onClick = {
                                    viewModel.candidateType("artist")
                                },
                                label = { Text(stringResource(R.string.music_map_artists)) }
                            )
                            Spacer(Modifier.width(8.dp))
                            FilterChip(
                                selected = state.candidateType == "playlist",
                                enabled = !state.busy,
                                onClick = {
                                    viewModel.candidateType("playlist")
                                },
                                label = { Text(stringResource(R.string.music_map_playlists)) }
                            )
                        }
                    }
                    items(detail?.artists.orEmpty(), key = { "edit-" + it.linkId }) { link ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(link.artist.name, Modifier.weight(1f))
                            TextButton(enabled = !state.busy, onClick = {
                                viewModel.editArtist(
                                    MusicMapCandidate(link.artist.id, link.artist.name, link.artist.avatarUrl),
                                    link
                                )
                            }) {
                                Text(stringResource(R.string.manage_edit))
                            }
                            TextButton(enabled = !state.busy, onClick = { viewModel.removeArtist(link.linkId) }) {
                                Text(stringResource(R.string.music_map_unlink))
                            }
                        }
                    }
                    itemsIndexed(detail?.playlists.orEmpty(), key = { _, p -> "edit-" + p.id }) { index, playlist ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(playlist.title, Modifier.weight(1f))
                            TextButton(
                                enabled = !state.busy && index > 0,
                                onClick = { viewModel.movePlaylist(playlist.id, -1) }
                            ) { Text("↑") }
                            TextButton(
                                enabled = !state.busy && index < detail!!.playlists.lastIndex,
                                onClick = { viewModel.movePlaylist(playlist.id, 1) }
                            ) { Text("↓") }
                            TextButton(enabled = !state.busy, onClick = { viewModel.removePlaylist(playlist.id) }) {
                                Text(stringResource(R.string.music_map_unlink))
                            }
                        }
                    }
                    item {
                        OutlinedTextField(
                            state.candidateQuery,
                            viewModel::searchCandidates,
                            label = { Text(stringResource(R.string.music_map_find_content)) },
                            enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (state.searching) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    items(state.candidates, key = { "candidate-" + it.id }) { candidate ->
                        val linked =
                            state.candidateType == "playlist" &&
                                detail?.playlists?.any { it.id == candidate.id } == true
                        TextButton(enabled = !state.busy && !linked, onClick = {
                            if (state.candidateType == "artist") {
                                viewModel.editArtist(candidate)
                            } else {
                                viewModel.addPlaylist(candidate.id)
                            }
                        }) { Text("+ " + candidate.title) }
                    }
                    item {
                        TextButton(enabled = !state.busy, onClick = viewModel::rebuild) {
                            Text(stringResource(R.string.music_map_rebuild))
                        }
                    }
                }
            }
            item { TextButton(onClick = { credits = true }) { Text(stringResource(R.string.music_map_credits)) } }
        }
    }
    if (state.preferencesOpen) MusicMapPreferencesDialog(state, viewModel)
    state.editorArtist?.let { candidate ->
        AlertDialog(
            onDismissRequest = { viewModel.editArtist(null) },
            title = { Text(candidate.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row {
                        FilterChip(
                            selected = state.editorKind == "ORIGIN",
                            enabled = !state.busy,
                            onClick = {
                                viewModel.kind("ORIGIN")
                            },
                            label = { Text(stringResource(R.string.music_map_origin)) }
                        )
                        Spacer(Modifier.width(8.dp))
                        FilterChip(
                            selected = state.editorKind == "BASE",
                            enabled = !state.busy,
                            onClick = { viewModel.kind("BASE") },
                            label = { Text(stringResource(R.string.music_map_base)) }
                        )
                    }
                    OutlinedTextField(
                        state.editorNote,
                        viewModel::note,
                        enabled = !state.busy,
                        label = { Text(stringResource(R.string.music_map_source_note)) },
                        isError =
                            state.editorNote.length > 500
                    )
                    state.error?.let {
                        Text(
                            stringResource(
                                if (it ==
                                    AppError.CONFLICT
                                ) {
                                    R.string.music_map_conflict
                                } else {
                                    it.message()
                                }
                            ),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !state.busy && state.editorNote.trim().length in 1..500,
                    onClick = viewModel::saveArtist
                ) { Text(stringResource(R.string.manage_save)) }
            },
            dismissButton = {
                TextButton(enabled = !state.busy, onClick = { viewModel.editArtist(null) }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
    if (credits) {
        AlertDialog(
            onDismissRequest = { credits = false },
            title = { Text(stringResource(R.string.music_map_credits)) },
            text = { Text(stringResource(R.string.music_map_source_attribution)) },
            confirmButton = {
                TextButton(onClick = { credits = false }) { Text(stringResource(R.string.music_map_close)) }
            }
        )
    }
}

@Composable
private fun MusicMapPreferencesDialog(state: MusicMapUiState, viewModel: MusicMapViewModel) {
    var enabled by remember(state.preferences?.epoch) { mutableStateOf(state.preferences?.enabled == true) }
    var code by remember(state.preferences?.confirmationId) { mutableStateOf(state.preferences?.regionCode) }
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { viewModel.preferences(false) },
        title = { Text(stringResource(R.string.music_map_contribution)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.music_map_consent_help))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.music_map_enable), Modifier.weight(1f))
                    Switch(enabled = !state.busy, checked = enabled, onCheckedChange = { enabled = it })
                }
                if (enabled) {
                    Text(stringResource(R.string.music_map_current_region))
                    OutlinedTextField(
                        query,
                        { query = it },
                        enabled = !state.busy,
                        singleLine = true,
                        label = { Text(stringResource(R.string.music_map_find_region)) }
                    )
                    LazyColumn(Modifier.fillMaxWidth().height(200.dp)) {
                        items(
                            state.regions.filter {
                                searchText(it.name).contains(searchText(query))
                            },
                            key = { it.code }
                        ) { region ->
                            Row(
                                Modifier.fillMaxWidth().clickable(enabled = !state.busy) { code = region.code },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = code == region.code, enabled = !state.busy, onClick = {
                                    code =
                                        region.code
                                })
                                Text(region.name)
                            }
                        }
                    }
                }
                state.error?.let { Text(stringResource(it.message()), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !state.busy && (!enabled || code != null),
                onClick = { viewModel.savePreferences(enabled, code) }
            ) { Text(stringResource(R.string.manage_save)) }
        },
        dismissButton = {
            TextButton(enabled = !state.busy, onClick = { viewModel.preferences(false) }) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
