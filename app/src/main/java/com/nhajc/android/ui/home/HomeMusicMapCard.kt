package com.nhajc.android.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nhajc.android.R
import com.nhajc.android.ui.common.MediaListItem
import com.nhajc.android.ui.common.message
import com.nhajc.android.ui.musicmap.VietnamMap
import kotlin.uuid.Uuid

@Composable
internal fun HomeMusicMapCard(
    state: HomeMusicMapState,
    onOpenMap: () -> Unit,
    onOpenRegion: (String) -> Unit,
    onPlaySong: (Uuid) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(modifier.fillMaxWidth().testTag("home-music-map-preview")) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.music_map_title),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = onOpenMap, modifier = Modifier.testTag("home-music-map")) {
                        Text(stringResource(R.string.home_music_map_explore))
                    }
                }
                Text(stringResource(R.string.home_music_map_summary), style = MaterialTheme.typography.bodySmall)
            }
            if (state.regions.isNotEmpty()) {
                VietnamMap(
                    state.regions,
                    state.overview?.regions.orEmpty(),
                    "VN",
                    onOpenRegion,
                    Modifier.fillMaxWidth().height(240.dp).testTag("home-music-map-canvas"),
                    interactive = false
                )
            }
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            Column(
                Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(stringResource(R.string.home_music_map_hint), style = MaterialTheme.typography.bodySmall)
                if (state.overview?.cached == true || state.overview?.stale == true) {
                    Text(stringResource(R.string.music_map_cached), style = MaterialTheme.typography.labelSmall)
                }
                if (state.error != null) {
                    Text(
                        stringResource(state.error.message()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = onRetry, enabled = !state.loading) {
                        Text(stringResource(R.string.try_again))
                    }
                } else if (!state.loading && state.songs.isEmpty()) {
                    Text(
                        stringResource(R.string.home_music_map_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            state.songs.forEach { song ->
                MediaListItem(
                    title = song.title,
                    subtitle = song.artists.joinToString(", ") { it.name },
                    imageUrl = song.coverUrl,
                    fallbackIcon = Icons.Outlined.MusicNote,
                    onClick = { onPlaySong(song.id) },
                    modifier = Modifier.testTag("home-map-play:${song.id}")
                )
            }
        }
    }
}
