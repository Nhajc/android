package com.nhajc.android.ui.admin

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nhajc.android.R
import com.nhajc.android.data.model.AdminError
import com.nhajc.android.data.model.AdminFile
import com.nhajc.android.data.model.AdminSong
import com.nhajc.android.data.model.Release
import com.nhajc.android.data.model.ReleaseType
import com.nhajc.android.ui.theme.NhajcTheme
import kotlin.uuid.Uuid
import sh.calvin.reorderable.ReorderableCollectionItemScope

@Composable
fun AdminScreen(
    onBack: () -> Unit,
    onOpenArtists: () -> Unit,
    onOpenGenres: () -> Unit,
    onOpenReleases: () -> Unit,
    modifier: Modifier = Modifier
) {
    AdminScaffold(stringResource(R.string.admin_title_home), onBack, modifier) {
        item { AdminHero() }
        item {
            AdminDestination(
                R.string.search_artists,
                R.string.admin_artists_description,
                Icons.Default.Person,
                onOpenArtists
            )
        }
        item {
            AdminDestination(
                R.string.admin_genres,
                R.string.admin_genres_description,
                Icons.Default.Category,
                onOpenGenres
            )
        }
        item {
            AdminDestination(
                R.string.search_releases,
                R.string.admin_releases_description,
                Icons.Default.Album,
                onOpenReleases
            )
        }
    }
}

@Preview(name = "Admin Light", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Admin Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AdminScreenPreview() {
    NhajcTheme(darkTheme = isSystemInDarkTheme()) {
        AdminScreen(onBack = {}, onOpenArtists = {}, onOpenGenres = {}, onOpenReleases = {})
    }
}

@Composable
private fun AdminHero() {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Default.LibraryMusic, null, Modifier.size(30.dp), tint = MaterialTheme.colorScheme.primary)
            Text(
                stringResource(R.string.admin_catalog_heading),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                stringResource(R.string.admin_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun AdminDestination(title: Int, description: Int, icon: ImageVector, onClick: () -> Unit) {
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                Modifier.size(
                    48.dp
                ).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, Modifier.size(25.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backEnabled: Boolean = true,
    listState: LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            TopAppBar(
                title = {
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = backEnabled) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
fun AdminErrorMessage(error: AdminError, onRetry: (() -> Unit)?) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(error.message()), color = MaterialTheme.colorScheme.error)
        if (onRetry != null) {
            TextButton(onClick = onRetry) { Text(stringResource(R.string.search_retry)) }
        }
    }
}

@Composable
fun AdminSavedBanner() {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
            Text(
                stringResource(R.string.admin_saved),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
fun AdminListHeader(count: Int, @StringRes addLabel: Int, onAdd: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            pluralStringResource(R.plurals.admin_items_loaded, count, count),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FilledTonalButton(onClick = onAdd, shape = RoundedCornerShape(14.dp)) {
            Icon(Icons.Default.Add, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(addLabel))
        }
    }
}

@Composable
fun AdminSearchField(query: String, @StringRes label: Int, onQueryChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        label = { Text(stringResource(label)) },
        leadingIcon = { Icon(Icons.Default.Search, null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Close, stringResource(R.string.search_clear))
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        isError = query.trim().length > 100,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
fun CatalogCard(
    title: String,
    subtitle: String?,
    image: String?,
    artist: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(enabled = onClick != null) { onClick?.invoke() }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                Modifier.size(54.dp).clip(if (artist) CircleShape else RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (artist) Icons.Default.Person else Icons.Default.Album,
                    null,
                    Modifier.size(26.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
                if (!image.isNullOrBlank()) {
                    AsyncImage(
                        image,
                        null,
                        Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                subtitle?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (onClick ==
                            null
                        ) {
                            4
                        } else {
                            2
                        },
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (onClick !=
                null
            ) {
                Icon(
                    Icons.Default.ChevronRight,
                    null,
                    Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun ReleaseCard(release: Release, onClick: (() -> Unit)? = null) = CatalogCard(
    release.title,
    listOf(
        release.artists.joinToString(", ") { it.name },
        release.releaseDate.toString(),
        stringResource(release.releaseType.label())
    ).filter {
        it.isNotEmpty()
    }.joinToString(" · "),
    release.coverUrl,
    onClick = onClick
)

@Composable
fun CatalogActionRow(busy: Boolean, edit: () -> Unit, delete: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = edit, enabled = !busy) { Text(stringResource(R.string.manage_edit)) }
        TextButton(onClick = delete, enabled = !busy) { Text(stringResource(R.string.manage_delete)) }
    }
}

@Composable
fun AdminDeleteDialog(
    title: String,
    @StringRes message: Int,
    error: AdminError?,
    busy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.manage_delete_title, title)) },
        text = {
            Column {
                Text(stringResource(message))
                error?.let {
                    Text(stringResource(it.message()), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = onConfirm) {
                Text(stringResource(R.string.manage_delete))
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun FormPanel(title: Int, content: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
fun AdminTextField(value: String, label: Int, busy: Boolean, limit: Int, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, label = { Text(stringResource(label)) }, enabled = !busy,
        singleLine = true, shape = RoundedCornerShape(14.dp), isError = value.trim().length > limit,
        supportingText = {
            Text(stringResource(R.string.admin_character_limit, limit))
        }, modifier = Modifier.fillMaxWidth()
    )
}

@Composable
fun FileSelection(file: AdminFile?, image: Boolean, busy: Boolean, onPick: () -> Unit, onRemove: () -> Unit) {
    FormPanel(if (image) R.string.admin_image_optional else R.string.admin_audio_file) {
        if (image &&
            file != null
        ) {
            AsyncImage(
                file.uri,
                null,
                Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(14.dp)),
                contentScale = ContentScale.Fit
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                if (image) Icons.Default.Image else Icons.Default.AudioFile,
                null,
                Modifier.size(28.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    file?.name ?: stringResource(R.string.admin_no_file_selected),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                file?.size?.let {
                    Text(
                        stringResource(R.string.admin_file_size, it / 1024),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (file !=
                null
            ) {
                IconButton(onClick = onRemove, enabled = !busy) {
                    Icon(Icons.Default.Close, stringResource(R.string.admin_remove_file))
                }
            }
        }
        OutlinedButton(
            onClick = onPick,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Default.Add, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(if (image) R.string.admin_choose_image else R.string.admin_choose_flac))
        }
        Text(
            stringResource(if (image) R.string.admin_image_requirements else R.string.admin_audio_requirements),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun SaveButton(busy: Boolean, onClick: () -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    Button(
        {
            keyboard?.hide()
            focus.clearFocus()
            onClick()
        },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        } else {
            Icon(Icons.Default.Check, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(stringResource(if (busy) R.string.admin_saving else R.string.admin_save))
    }
}

@Composable fun MoreButton(loading: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.search_load_more))
    }
}

@Composable fun AdminLoading() {
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

/** Song row for release ordering. Call it inside a `ReorderableItem` keyed `song:<id>`. */
@Composable
fun ReorderableCollectionItemScope.ReorderSongRow(
    song: AdminSong,
    position: Int,
    previous: Uuid?,
    next: Uuid?,
    dragging: Boolean,
    enabled: Boolean,
    onMove: (Uuid, Uuid) -> Unit
) {
    val up = stringResource(R.string.admin_move_song_up)
    val down = stringResource(R.string.admin_move_song_down)
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("release-song:${song.id}"),
        shape = RoundedCornerShape(14.dp),
        tonalElevation = if (dragging) 8.dp else 1.dp
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                position.toString(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(song.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Box(
                Modifier.size(48.dp).testTag("drag-song:${song.id}")
                    .longPressDraggableHandle(enabled = enabled)
                    .semantics {
                        customActions = if (!enabled) {
                            emptyList()
                        } else {
                            listOfNotNull(
                                previous?.let {
                                    CustomAccessibilityAction(up) {
                                        onMove(song.id, it)
                                        true
                                    }
                                },
                                next?.let {
                                    CustomAccessibilityAction(down) {
                                        onMove(song.id, it)
                                        true
                                    }
                                }
                            )
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.DragHandle,
                    stringResource(R.string.admin_drag_song),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

fun songKey(id: Uuid) = "song:$id"

fun songId(key: Any): Uuid = Uuid.parse((key as String).removePrefix("song:"))

fun ReleaseType.label() = when (this) {
    ReleaseType.ALBUM -> R.string.admin_album
    ReleaseType.SINGLE -> R.string.admin_single
    ReleaseType.EP -> R.string.admin_ep
    ReleaseType.COMPILATION -> R.string.admin_compilation
    ReleaseType.UNKNOWN -> R.string.admin_unknown_type
}

@StringRes
fun AdminError.message(): Int = when (this) {
    AdminError.ARTIST_IN_USE -> R.string.manage_artist_in_use
    AdminError.INVALID_INPUT -> R.string.admin_invalid_input
    AdminError.INVALID_DATE -> R.string.admin_invalid_date
    AdminError.ARTISTS_REQUIRED -> R.string.admin_artists_required
    AdminError.TOO_MANY_SELECTIONS -> R.string.admin_too_many_selections
    AdminError.GENRE_EXISTS -> R.string.admin_genre_exists
    AdminError.INVALID_IMAGE -> R.string.error_invalid_image
    AdminError.INVALID_AUDIO -> R.string.admin_invalid_audio
    AdminError.IMAGE_TOO_LARGE -> R.string.admin_image_too_large
    AdminError.AUDIO_TOO_LARGE -> R.string.admin_audio_too_large
    AdminError.FILE_UNAVAILABLE -> R.string.admin_file_unavailable
    AdminError.NETWORK -> R.string.error_network
    AdminError.SESSION_ENDED -> R.string.error_session_ended
    AdminError.FORBIDDEN -> R.string.admin_access_required
    AdminError.NOT_FOUND -> R.string.admin_not_found
    AdminError.CONFLICT -> R.string.admin_conflict
    AdminError.TOO_LARGE -> R.string.admin_too_large
    AdminError.UNSUPPORTED_AUDIO -> R.string.admin_unsupported_audio
    AdminError.BUSY -> R.string.admin_server_busy
    AdminError.UNAVAILABLE -> R.string.admin_service_unavailable
    AdminError.INVALID_RESPONSE -> R.string.error_invalid_response
    AdminError.SERVER -> R.string.error_server
    AdminError.ORDER_CHANGED -> R.string.admin_order_changed
}
