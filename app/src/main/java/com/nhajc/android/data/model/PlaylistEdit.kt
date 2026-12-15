package com.nhajc.android.data.model

import android.net.Uri

data class PlaylistEdit(
    val title: String,
    val isPrivate: Boolean,
    val coverUrl: String?,
    val songs: List<Song>,
    val revision: Long,
    val image: Uri? = null
)
