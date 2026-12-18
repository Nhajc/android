package com.nhajc.android.data.model

import kotlin.time.Instant
import kotlin.uuid.Uuid

data class MusicRegion(
    val code: String,
    val name: String,
    val centerLat: Double,
    val centerLon: Double,
    val west: Double,
    val south: Double,
    val east: Double,
    val north: Double
)

data class MusicRegionStatus(val code: String, val intensity: Int, val dataStatus: String)

data class MusicMapOverview(
    val version: String,
    val snapshotId: String?,
    val asOf: Instant?,
    val period: Int,
    val stale: Boolean,
    val regions: List<MusicRegionStatus>,
    val cached: Boolean = false
)

data class MusicArtistLink(val linkId: Uuid, val artist: ArtistSummary, val kind: String, val note: String)

data class MusicPlaylist(val id: Uuid, val title: String, val coverUrl: String?, val owner: String)

data class MusicMapDetail(
    val region: MusicRegion,
    val snapshotId: String?,
    val asOf: Instant?,
    val period: Int,
    val stale: Boolean,
    val dataStatus: String,
    val intensity: Int,
    val songs: List<Song>,
    val artists: List<MusicArtistLink>,
    val playlists: List<MusicPlaylist>,
    val cached: Boolean = false
)

data class MusicMapPreferences(
    val actor: String,
    val enabled: Boolean = false,
    val epoch: String? = null,
    val confirmationId: String? = null,
    val regionCode: String? = null,
    val confirmedAt: Instant? = null,
    val expiresAt: Instant? = null
) {
    fun usable(now: Instant) = enabled && epoch != null && confirmationId != null &&
        confirmedAt != null && expiresAt != null && now >= confirmedAt && now < expiresAt
}

data class MusicMapCandidate(val id: Uuid, val title: String, val imageUrl: String?)
