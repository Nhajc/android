package com.nhajc.android.ui.musicmap

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.nhajc.android.R
import com.nhajc.android.data.model.MusicMapArtistLink
import com.nhajc.android.data.model.MusicMapAssignmentCandidate
import com.nhajc.android.data.model.MusicMapError
import com.nhajc.android.data.model.MusicMapRegionStatus
import com.nhajc.android.data.model.MusicRegion
import com.nhajc.android.data.repository.searchText
import com.nhajc.android.ui.common.CoverImage
import com.nhajc.android.ui.theme.NhajcTheme
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillOpacity
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconSize
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource

@Composable
fun MusicMapScreen(
    onBack: () -> Unit,
    onArtist: (Uuid) -> Unit,
    onPlaylist: (Uuid) -> Unit,
    onRelease: (Uuid) -> Unit,
    viewModel: MusicMapViewModel = hiltViewModel(),
    initialRegion: String = "VN"
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current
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

    MusicMapScreen(
        uiState = uiState,
        onBack = onBack,
        onArtist = onArtist,
        onPlaylist = onPlaylist,
        onRelease = onRelease,
        onRefresh = viewModel::refresh,
        onQueryChange = viewModel::query,
        onListModeChange = viewModel::listMode,
        onTabSelect = viewModel::tab,
        onRegionSelect = viewModel::select,
        onPeriodSelect = viewModel::period,
        onSettingsOpenChange = viewModel::setSettingsOpen,
        onSettingsSave = viewModel::saveSettings,
        onSongClick = viewModel::play,
        onCandidateTypeSelect = viewModel::candidateType,
        onCandidateQueryChange = viewModel::searchCandidates,
        onEditArtist = viewModel::editArtist,
        onKindSelect = viewModel::kind,
        onNoteChange = viewModel::note,
        onSaveArtist = viewModel::saveArtist,
        onRemoveArtist = viewModel::removeArtist,
        onAddPlaylist = viewModel::addPlaylist,
        onRemovePlaylist = viewModel::removePlaylist,
        onMovePlaylist = viewModel::movePlaylist,
        onRebuild = viewModel::rebuild
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MusicMapScreen(
    uiState: MusicMapUiState,
    onBack: () -> Unit,
    onArtist: (Uuid) -> Unit,
    onPlaylist: (Uuid) -> Unit,
    onRelease: (Uuid) -> Unit,
    onRefresh: () -> Unit,
    onQueryChange: (String) -> Unit,
    onListModeChange: (Boolean) -> Unit,
    onTabSelect: (Int) -> Unit,
    onRegionSelect: (String) -> Unit,
    onPeriodSelect: (Int) -> Unit,
    onSettingsOpenChange: (Boolean) -> Unit,
    onSettingsSave: (enabled: Boolean, code: String?) -> Unit,
    onSongClick: (index: Int) -> Unit,
    onCandidateTypeSelect: (String) -> Unit,
    onCandidateQueryChange: (String) -> Unit,
    onEditArtist: (MusicMapAssignmentCandidate?, MusicMapArtistLink?) -> Unit,
    onKindSelect: (String) -> Unit,
    onNoteChange: (String) -> Unit,
    onSaveArtist: () -> Unit,
    onRemoveArtist: (Uuid) -> Unit,
    onAddPlaylist: (Uuid) -> Unit,
    onRemovePlaylist: (Uuid) -> Unit,
    onMovePlaylist: (id: Uuid, offset: Int) -> Unit,
    onRebuild: () -> Unit,
    modifier: Modifier = Modifier
) {
    var credits by remember { mutableStateOf(false) }
    Scaffold(modifier = modifier, topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.music_map_title)) },
            navigationIcon = {
                IconButton(onClick = onBack, enabled = !uiState.busy) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
                }
            },
            actions = {
                IconButton(onClick = { onSettingsOpenChange(true) }, enabled = !uiState.busy) {
                    Icon(Icons.Outlined.Settings, stringResource(R.string.music_map_contribution))
                }
                IconButton(onClick = onRefresh, enabled = !uiState.busy && !uiState.loading) {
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
                        selected = uiState.days == 7,
                        enabled = !uiState.busy,
                        onClick = { onPeriodSelect(7) },
                        label = { Text(stringResource(R.string.music_map_seven)) }
                    )
                    FilterChip(
                        selected = uiState.days == 30,
                        enabled = !uiState.busy,
                        onClick = { onPeriodSelect(30) },
                        label = { Text(stringResource(R.string.music_map_thirty)) }
                    )
                    FilterChip(
                        selected = uiState.listMode,
                        onClick = { onListModeChange(!uiState.listMode) },
                        label = {
                            Text(
                                stringResource(
                                    if (uiState.listMode) R.string.music_map_show_map else R.string.music_map_show_list
                                )
                            )
                        }
                    )
                }
                OutlinedTextField(
                    value = uiState.query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth().testTag("music-map-region-search"),
                    singleLine = true,
                    label = { Text(stringResource(R.string.music_map_find_region)) }
                )
            }
            item {
                if (uiState.listMode || uiState.query.isNotBlank()) {
                    val query = searchText(uiState.query)
                    val regions = uiState.regions.filter { query.isBlank() || searchText(it.name).contains(query) }
                    LazyColumn(Modifier.fillMaxWidth().height(240.dp)) {
                        items(regions, key = { it.code }) { region ->
                            ListItem(
                                headlineContent = { Text(region.name) },
                                supportingContent = { Text(region.code) },
                                modifier = Modifier.clickable(enabled = !uiState.busy) {
                                    onRegionSelect(region.code)
                                    onQueryChange("")
                                }
                            )
                        }
                    }
                    if (regions.isEmpty()) Text(stringResource(R.string.music_map_no_regions))
                } else if (uiState.regions.isNotEmpty()) {
                    VietnamMap(
                        uiState.regions,
                        uiState.overview?.regions.orEmpty(),
                        uiState.selected,
                        onRegionSelect,
                        Modifier.fillMaxWidth().height(340.dp)
                    )
                }
                TextButton(enabled = !uiState.busy, onClick = { onRegionSelect("VN") }) {
                    Text(stringResource(R.string.music_map_all_vietnam))
                }
                Text(stringResource(R.string.music_map_legend), style = MaterialTheme.typography.labelSmall)
            }
            if (uiState.loading || uiState.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            uiState.error?.let { error ->
                item {
                    Text(
                        stringResource(error.message()),
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(enabled = !uiState.busy && !uiState.loading, onClick = onRefresh) {
                        Text(stringResource(R.string.try_again))
                    }
                }
            }
            item {
                val title = uiState.detail?.regionName
                    ?: uiState.regions.firstOrNull { it.code == uiState.selected }?.name
                    ?: stringResource(R.string.music_map_all_vietnam)
                Text(title, style = MaterialTheme.typography.headlineSmall)
                uiState.detail?.let { detail ->
                    val timestamp = detail.asOf?.toString()?.replace('T', ' ')?.take(16)
                    if (timestamp != null) {
                        Text(
                            stringResource(R.string.music_map_updated, timestamp),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    if (detail.stale) {
                        Text(
                            stringResource(R.string.music_map_stale),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                if (uiState.settings?.canContributeAt(Clock.System.now()) != true) {
                    TextButton(enabled = !uiState.busy, onClick = { onSettingsOpenChange(true) }) {
                        Text(stringResource(R.string.music_map_help_contribute))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val labels =
                        listOf(R.string.music_map_top, R.string.music_map_artists, R.string.music_map_playlists)
                    labels.forEachIndexed { index, label ->
                        FilterChip(
                            selected = uiState.tab == index,
                            onClick = { onTabSelect(index) },
                            label = { Text(stringResource(label)) }
                        )
                    }
                }
                if (uiState.isAdmin && uiState.selected != "VN") {
                    TextButton(
                        enabled = !uiState.busy,
                        onClick = { onTabSelect(if (uiState.tab == 3) 0 else 3) }
                    ) {
                        Text(stringResource(R.string.music_map_manage))
                    }
                }
            }
            val detail = uiState.detail
            when (uiState.tab) {
                0 -> {
                    if (detail?.songs.isNullOrEmpty() && !uiState.loading) {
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
                            modifier = Modifier.clickable { onSongClick(index) }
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

                3 -> if (uiState.isAdmin && uiState.selected != "VN") {
                    item {
                        Text(stringResource(R.string.music_map_admin_help))
                        Row {
                            FilterChip(
                                selected = uiState.candidateType == "artist",
                                enabled = !uiState.busy,
                                onClick = {
                                    onCandidateTypeSelect("artist")
                                },
                                label = { Text(stringResource(R.string.music_map_artists)) }
                            )
                            Spacer(Modifier.width(8.dp))
                            FilterChip(
                                selected = uiState.candidateType == "playlist",
                                enabled = !uiState.busy,
                                onClick = {
                                    onCandidateTypeSelect("playlist")
                                },
                                label = { Text(stringResource(R.string.music_map_playlists)) }
                            )
                        }
                    }
                    items(detail?.artists.orEmpty(), key = { "edit-" + it.linkId }) { link ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(link.artist.name, Modifier.weight(1f))
                            TextButton(enabled = !uiState.busy, onClick = {
                                onEditArtist(
                                    MusicMapAssignmentCandidate(link.artist.id, link.artist.name),
                                    link
                                )
                            }) {
                                Text(stringResource(R.string.manage_edit))
                            }
                            TextButton(enabled = !uiState.busy, onClick = { onRemoveArtist(link.linkId) }) {
                                Text(stringResource(R.string.music_map_unlink))
                            }
                        }
                    }
                    itemsIndexed(detail?.playlists.orEmpty(), key = { _, p -> "edit-" + p.id }) { index, playlist ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(playlist.title, Modifier.weight(1f))
                            TextButton(
                                enabled = !uiState.busy && index > 0,
                                onClick = { onMovePlaylist(playlist.id, -1) }
                            ) { Text("↑") }
                            TextButton(
                                enabled = !uiState.busy && index < detail!!.playlists.lastIndex,
                                onClick = { onMovePlaylist(playlist.id, 1) }
                            ) { Text("↓") }
                            TextButton(enabled = !uiState.busy, onClick = { onRemovePlaylist(playlist.id) }) {
                                Text(stringResource(R.string.music_map_unlink))
                            }
                        }
                    }
                    item {
                        OutlinedTextField(
                            uiState.candidateQuery,
                            onCandidateQueryChange,
                            label = { Text(stringResource(R.string.music_map_find_content)) },
                            enabled = !uiState.busy,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (uiState.searching) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    items(uiState.candidates, key = { "candidate-" + it.id }) { candidate ->
                        val linked =
                            uiState.candidateType == "playlist" &&
                                detail?.playlists?.any { it.id == candidate.id } == true
                        TextButton(enabled = !uiState.busy && !linked, onClick = {
                            if (uiState.candidateType == "artist") {
                                onEditArtist(candidate, null)
                            } else {
                                onAddPlaylist(candidate.id)
                            }
                        }) { Text("+ " + candidate.title) }
                    }
                    item {
                        TextButton(enabled = !uiState.busy, onClick = onRebuild) {
                            Text(stringResource(R.string.music_map_rebuild))
                        }
                    }
                }
            }
            item { TextButton(onClick = { credits = true }) { Text(stringResource(R.string.music_map_credits)) } }
        }
    }
    if (uiState.settingsOpen) {
        MusicMapSettingsDialog(uiState, onDismiss = { onSettingsOpenChange(false) }, onSave = onSettingsSave)
    }
    uiState.editorArtist?.let { candidate ->
        AlertDialog(
            onDismissRequest = { onEditArtist(null, null) },
            title = { Text(candidate.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row {
                        FilterChip(
                            selected = uiState.editorKind == "ORIGIN",
                            enabled = !uiState.busy,
                            onClick = {
                                onKindSelect("ORIGIN")
                            },
                            label = { Text(stringResource(R.string.music_map_origin)) }
                        )
                        Spacer(Modifier.width(8.dp))
                        FilterChip(
                            selected = uiState.editorKind == "BASE",
                            enabled = !uiState.busy,
                            onClick = { onKindSelect("BASE") },
                            label = { Text(stringResource(R.string.music_map_base)) }
                        )
                    }
                    OutlinedTextField(
                        uiState.editorNote,
                        onNoteChange,
                        enabled = !uiState.busy,
                        label = { Text(stringResource(R.string.music_map_source_note)) },
                        isError =
                            uiState.editorNote.length > 500
                    )
                    uiState.error?.let {
                        Text(
                            stringResource(it.message()),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !uiState.busy && uiState.editorNote.trim().length in 1..500,
                    onClick = onSaveArtist
                ) { Text(stringResource(R.string.manage_save)) }
            },
            dismissButton = {
                TextButton(enabled = !uiState.busy, onClick = { onEditArtist(null, null) }) {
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
private fun MusicMapSettingsDialog(
    uiState: MusicMapUiState,
    onDismiss: () -> Unit,
    onSave: (enabled: Boolean, code: String?) -> Unit
) {
    var enabled by remember(uiState.settings?.epoch) { mutableStateOf(uiState.settings?.enabled == true) }
    var code by remember(uiState.settings?.confirmationId) { mutableStateOf(uiState.settings?.regionCode) }
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { onDismiss() },
        title = { Text(stringResource(R.string.music_map_contribution)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.music_map_consent_help))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.music_map_enable), Modifier.weight(1f))
                    Switch(enabled = !uiState.busy, checked = enabled, onCheckedChange = { enabled = it })
                }
                if (enabled) {
                    Text(stringResource(R.string.music_map_current_region))
                    OutlinedTextField(
                        query,
                        { query = it },
                        enabled = !uiState.busy,
                        singleLine = true,
                        label = { Text(stringResource(R.string.music_map_find_region)) }
                    )
                    LazyColumn(Modifier.fillMaxWidth().height(200.dp)) {
                        items(
                            uiState.regions.filter {
                                searchText(it.name).contains(searchText(query))
                            },
                            key = { it.code }
                        ) { region ->
                            Row(
                                Modifier.fillMaxWidth().clickable(enabled = !uiState.busy) { code = region.code },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = code == region.code, enabled = !uiState.busy, onClick = {
                                    code =
                                        region.code
                                })
                                Text(region.name)
                            }
                        }
                    }
                }
                uiState.error?.let { Text(stringResource(it.message()), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !uiState.busy && (!enabled || code != null),
                onClick = { onSave(enabled, code) }
            ) { Text(stringResource(R.string.manage_save)) }
        },
        dismissButton = {
            TextButton(enabled = !uiState.busy, onClick = { onDismiss() }) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

private val MAP_COLORS = arrayOf("#52617A", "#397BAB", "#219DAB", "#20C39B", "#F1CC65")

@Composable
fun VietnamMap(
    regions: List<MusicRegion>,
    statuses: List<MusicMapRegionStatus>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    interactive: Boolean = true
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val onPick by rememberUpdatedState(onSelect)
    val geo by produceState<String?>(null) {
        value = withContext(Dispatchers.IO) {
            context.assets.open("music-map/vietnam-provinces.geojson").bufferedReader().use { it.readText() }
        }
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var ready by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    if (geo == null) {
        Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val mapView = remember(context) {
        MapLibre.getInstance(context)
        MapView(context).apply { onCreate(Bundle()) }
    }
    DisposableEffect(mapView, owner) {
        var started = false
        var resumed = false
        var destroyed = false
        val observer = LifecycleEventObserver { _, event ->
            if (!destroyed) {
                when (event) {
                    Lifecycle.Event.ON_START -> {
                        mapView.onStart()
                        started = true
                    }

                    Lifecycle.Event.ON_RESUME -> {
                        mapView.onResume()
                        resumed = true
                    }

                    Lifecycle.Event.ON_PAUSE -> {
                        if (resumed) mapView.onPause()
                        resumed = false
                    }

                    Lifecycle.Event.ON_STOP -> {
                        if (started) mapView.onStop()
                        started = false
                    }

                    Lifecycle.Event.ON_DESTROY -> {
                        mapView.onDestroy()
                        destroyed = true
                    }

                    else -> Unit
                }
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            if (!destroyed) {
                if (resumed) mapView.onPause()
                if (started) mapView.onStop()
                mapView.onDestroy()
            }
        }
    }
    Box(modifier) {
        AndroidView(factory = {
            mapView.apply {
                addOnDidFailLoadingMapListener { failed = true }
                getMapAsync { native ->
                    map = native
                    native.uiSettings.setAllGesturesEnabled(interactive)
                    native.uiSettings.isRotateGesturesEnabled = false
                    native.uiSettings.isTiltGesturesEnabled = false
                    native.setMinZoomPreference(3.0)
                    native.setMaxZoomPreference(10.0)
                    native.setStyle(
                        Style.Builder().fromJson(
                            """{"version":8,"sources":{},"layers":[{"id":"ocean","type":"background","paint":{"background-color":"#142238"}}]}"""
                        )
                    ) { style ->
                        style.addSource(GeoJsonSource("vn-regions", requireNotNull(geo)))
                        style.addLayer(
                            FillLayer(
                                "vn-fill",
                                "vn-regions"
                            ).withProperties(fillColor(MAP_COLORS[0]), fillOpacity(0.92f))
                        )
                        style.addLayer(
                            LineLayer("vn-outline", "vn-regions").withProperties(lineColor("#D3E3ED"), lineWidth(0.7f))
                        )
                        style.addLayer(
                            LineLayer("vn-selection", "vn-regions").withFilter(
                                Expression.eq(Expression.get("code"), Expression.literal(selected))
                            ).withProperties(lineColor("#FFFFFF"), lineWidth(3.0f))
                        )
                        val labels = JSONArray()
                        for (region in regions) {
                            style.addImage(
                                "label-" + region.code,
                                textBitmap(
                                    region.name
                                        .removePrefix("Tỉnh ").replace("Thành phố ", "TP. ")
                                )
                            )
                            labels.put(
                                JSONObject().put("type", "Feature")
                                    .put("properties", JSONObject().put("code", region.code))
                                    .put(
                                        "geometry",
                                        JSONObject().put("type", "Point").put(
                                            "coordinates",
                                            JSONArray().put(region.centerLon).put(region.centerLat)
                                        )
                                    )
                            )
                        }
                        // Explicit island labels remain associated with the province codes.
                        for ((code, name, lon, lat) in listOf(
                            listOf("48", "Hoàng Sa", 112.0, 16.5),
                            listOf("56", "Trường Sa", 114.2, 10.3)
                        )) {
                            val key = "island-" + code
                            style.addImage(key, textBitmap(name.toString()))
                            labels.put(
                                JSONObject().put("type", "Feature")
                                    .put("properties", JSONObject().put("code", code).put("label", key))
                                    .put(
                                        "geometry",
                                        JSONObject().put("type", "Point")
                                            .put("coordinates", JSONArray().put(lon).put(lat))
                                    )
                            )
                        }
                        style.addSource(
                            GeoJsonSource(
                                "vn-labels-source",
                                JSONObject().put("type", "FeatureCollection")
                                    .put("features", labels).toString()
                            )
                        )
                        style.addLayer(
                            SymbolLayer("vn-labels", "vn-labels-source").withProperties(
                                iconImage(
                                    Expression.coalesce(
                                        Expression.get("label"),
                                        Expression.concat(Expression.literal("label-"), Expression.get("code"))
                                    )
                                ),
                                iconSize(0.6f),
                                iconAllowOverlap(false),
                                iconIgnorePlacement(false)
                            )
                        )
                        native.addOnMapClickListener { point ->
                            val hits = native.queryRenderedFeatures(
                                native.projection.toScreenLocation(point),
                                "vn-labels",
                                "vn-fill"
                            )
                            hits.firstOrNull()?.getStringProperty("code")?.let { onPick(it) }
                            hits.isNotEmpty()
                        }
                        ready = true
                    }
                }
            }
        }, modifier = Modifier.fillMaxSize())
        if (failed) Text(stringResource(R.string.music_map_render_error), Modifier.align(Alignment.Center))
    }
    LaunchedEffect(ready, statuses) {
        if (!ready) return@LaunchedEffect
        val updated = withContext(Dispatchers.Default) {
            val intensityByRegion = statuses.associate { it.code to it.intensity.coerceIn(0, 4) }
            val root = JSONObject(requireNotNull(geo))
            val features = root.getJSONArray("features")
            for (i in 0 until features.length()) {
                val p = features.getJSONObject(i).getJSONObject("properties")
                p.put("intensity", intensityByRegion[p.getString("code")] ?: 0)
            }
            root.toString()
        }
        withContext(Dispatchers.Main.immediate) {
            map?.style?.getSourceAs<GeoJsonSource>("vn-regions")?.setGeoJson(updated)
            map?.style?.getLayerAs<FillLayer>("vn-fill")?.setProperties(
                fillColor(
                    Expression.match(
                        Expression.get("intensity"),
                        Expression.color(android.graphics.Color.parseColor(MAP_COLORS[0])),
                        *MAP_COLORS.drop(1).mapIndexed { index, color ->
                            Expression.stop(index + 1, Expression.color(android.graphics.Color.parseColor(color)))
                        }.toTypedArray()
                    )
                )
            )
        }
    }
    LaunchedEffect(ready, selected) {
        if (!ready) return@LaunchedEffect
        withContext(Dispatchers.Main.immediate) {
            map?.style?.getLayerAs<LineLayer>(
                "vn-selection"
            )?.setFilter(Expression.eq(Expression.get("code"), Expression.literal(selected)))
            val region = regions.firstOrNull { it.code == selected }
            val bounds = if (region == null) {
                LatLngBounds.from(24.0, 118.0, 6.0, 101.5)
            } else {
                LatLngBounds.from(region.north, region.east, region.south, region.west)
            }
            map?.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 30), 500)
        }
    }
}

private fun textBitmap(text: String): Bitmap {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 23f
        typeface = Typeface.DEFAULT_BOLD
        color = android.graphics.Color.WHITE
        setShadowLayer(3f, 0f, 1f, android.graphics.Color.BLACK)
    }
    val bitmap = Bitmap.createBitmap(paint.measureText(text).toInt() + 14, 36, Bitmap.Config.ARGB_8888)
    Canvas(bitmap).drawText(text, 7f, 26f, paint)
    return bitmap
}

@StringRes
fun MusicMapError.message(): Int = when (this) {
    MusicMapError.INVALID_INPUT -> R.string.error_invalid_input
    MusicMapError.FORBIDDEN -> R.string.error_forbidden
    MusicMapError.NOT_FOUND -> R.string.error_not_found
    MusicMapError.CONFLICT -> R.string.music_map_conflict
    MusicMapError.SESSION_ENDED -> R.string.error_session_ended
    MusicMapError.NETWORK -> R.string.error_network
    MusicMapError.INVALID_RESPONSE -> R.string.error_invalid_response
    MusicMapError.SERVER -> R.string.error_server
}

@Preview(name = "Music Map Light", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Music Map Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun MusicMapScreenPreview() {
    NhajcTheme(darkTheme = isSystemInDarkTheme()) {
        MusicMapScreen(
            uiState = MusicMapUiState(),
            onBack = {},
            onArtist = {},
            onPlaylist = {},
            onRelease = {},
            onRefresh = {},
            onQueryChange = {},
            onListModeChange = {},
            onTabSelect = {},
            onRegionSelect = {},
            onPeriodSelect = {},
            onSettingsOpenChange = {},
            onSettingsSave = { _, _ -> },
            onSongClick = {},
            onCandidateTypeSelect = {},
            onCandidateQueryChange = {},
            onEditArtist = { _, _ -> },
            onKindSelect = {},
            onNoteChange = {},
            onSaveArtist = {},
            onRemoveArtist = {},
            onAddPlaylist = {},
            onRemovePlaylist = {},
            onMovePlaylist = { _, _ -> },
            onRebuild = {}
        )
    }
}
