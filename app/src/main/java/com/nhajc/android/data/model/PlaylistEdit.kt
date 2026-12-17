package com.nhajc.android.data.model

import android.net.Uri
import kotlin.time.Instant

data class PlaylistEdit(
    val title: String,
    val isPrivate: Boolean,
    val coverUrl: String?,
    val songs: List<Song>,
    val updatedAt: Instant,
    val image: Uri? = null
)
