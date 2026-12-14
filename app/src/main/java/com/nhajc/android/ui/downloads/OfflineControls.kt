package com.nhajc.android.ui.downloads

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nhajc.android.R
import com.nhajc.android.data.model.OfflineStatus
import com.nhajc.android.data.model.Song

@Composable
fun OfflineMenuItem(songs: List<Song>, onClose: () -> Unit, single: Boolean = false) {
    if (LocalInspectionMode.current) {
        DropdownMenuItem(text = { Text(stringResource(R.string.download)) }, onClick = {}, enabled = false)
        return
    }
    val viewModel: OfflineActionsViewModel = hiltViewModel()
    val items by viewModel.items.collectAsStateWithLifecycle()
    val existing = if (single) items.firstOrNull { it.songId == songs.firstOrNull()?.id } else null
    val label = when (existing?.status) {
        null -> R.string.download
        OfflineStatus.COMPLETED -> R.string.offline_remove
        OfflineStatus.FAILED, OfflineStatus.PAUSED -> R.string.offline_retry
        else -> R.string.offline_cancel
    }
    val context = LocalContext.current
    var pending by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (pending) {
            viewModel.enqueue(songs)
            pending = false
        }
        onClose()
    }
    DropdownMenuItem(enabled = songs.isNotEmpty(), text = { Text(stringResource(label)) }, onClick = {
        if (existing != null) {
            if (existing.status == OfflineStatus.FAILED ||
                existing.status == OfflineStatus.PAUSED
            ) {
                viewModel.retry(existing.requestId)
            } else {
                viewModel.remove(existing.requestId)
            }
            onClose()
        } else if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            pending = true
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.enqueue(songs)
            onClose()
        }
    })
}

@Composable
fun OfflinePanel(viewModel: OfflineActionsViewModel = hiltViewModel()) {
    val downloads by viewModel.items.collectAsStateWithLifecycle()
    if (downloads.isEmpty()) return
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 260.dp), contentPadding = PaddingValues(12.dp)) {
        items(downloads, key = { it.requestId }) { item ->
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        when (item.status) {
                            OfflineStatus.DOWNLOADING -> stringResource(R.string.offline_downloading, item.percent)
                            OfflineStatus.COMPLETED -> stringResource(R.string.offline_completed)
                            OfflineStatus.FAILED -> stringResource(R.string.offline_failed)
                            OfflineStatus.PAUSED -> stringResource(R.string.offline_paused)
                            else -> stringResource(R.string.offline_queued)
                        } + " · " + item.quality
                    )
                    if (item.status == OfflineStatus.DOWNLOADING) {
                        LinearProgressIndicator(progress = { item.percent / 100f }, modifier = Modifier.fillMaxWidth())
                    }
                }
                if (item.status == OfflineStatus.FAILED || item.status == OfflineStatus.PAUSED) {
                    TextButton(onClick = {
                        viewModel.retry(item.requestId)
                    }) { Text(stringResource(R.string.offline_retry)) }
                }
                TextButton(onClick = {
                    viewModel.remove(item.requestId)
                }) {
                    Text(
                        stringResource(
                            if (item.status ==
                                OfflineStatus.COMPLETED
                            ) {
                                R.string.offline_remove
                            } else {
                                R.string.offline_cancel
                            }
                        )
                    )
                }
            }
        }
    }
}
