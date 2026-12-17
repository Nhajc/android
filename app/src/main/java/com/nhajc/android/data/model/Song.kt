package com.nhajc.android.data.model

import kotlin.time.Instant
import kotlin.uuid.Uuid

data class Song(
    val id: Uuid,
    val title: String,
    val trackNumber: Int,
    val durationSeconds: Int,
    val artists: List<ArtistSummary>,
    val releaseId: Uuid,
    val releaseTitle: String,
    val coverUrl: String?,
    val lastActivityAt: Instant? = null,
    val favoritedAt: Instant? = null,
    val fileQuality: AudioQuality? = null,
    val downloadedAt: Instant? = null
) {
    val isFavorited: Boolean get() = favoritedAt != null
    val isDownloaded: Boolean get() = downloadedAt != null
}
