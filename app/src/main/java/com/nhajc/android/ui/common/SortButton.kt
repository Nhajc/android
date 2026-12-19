package com.nhajc.android.ui.common

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nhajc.android.R
import com.nhajc.android.data.model.LibrarySort

@Composable
fun SortButton(
    options: List<LibrarySort>,
    selected: LibrarySort,
    onSelect: (LibrarySort) -> Unit,
    isPlaylist: Boolean = false,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        TextButton(onClick = { expanded = true }) {
            Icon(
                Icons.AutoMirrored.Outlined.Sort,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )

            Spacer(Modifier.width(8.dp))

            Text(stringResource(selected.label(isPlaylist)))
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            for (option in options) {
                DropdownMenuItem(
                    text = { Text(stringResource(option.label(isPlaylist))) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                    trailingIcon = if (option == selected) {
                        { Icon(Icons.Outlined.Check, contentDescription = null) }
                    } else {
                        null
                    }
                )
            }
        }
    }
}

@StringRes
private fun LibrarySort.label(isPlaylist: Boolean): Int = when (this) {
    LibrarySort.RECENT -> R.string.sort_recent
    LibrarySort.NAME -> R.string.sort_name
    LibrarySort.ARTIST -> if (isPlaylist) R.string.sort_owner else R.string.sort_artist
    LibrarySort.DOWNLOADED -> R.string.sort_downloaded
}
