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

data class MusicMapRegionStatus(val code: String, val intensity: Int)

data class MusicMapOverview(val snapshotId: String?, val stale: Boolean, val regions: List<MusicMapRegionStatus>)

data class MusicMapArtistLink(val linkId: Uuid, val artist: ArtistSummary, val kind: String, val note: String)

data class MusicMapPlaylist(val id: Uuid, val title: String, val coverUrl: String?, val owner: String)

data class MusicMapDetail(
    val regionName: String,
    val asOf: Instant?,
    val stale: Boolean,
    val songs: List<Song>,
    val artists: List<MusicMapArtistLink>,
    val playlists: List<MusicMapPlaylist>
)

data class MusicMapSettings(
    val enabled: Boolean = false,
    val epoch: Uuid? = null,
    val confirmationId: Uuid? = null,
    val regionCode: String? = null,
    val confirmedAt: Instant? = null,
    val expiresAt: Instant? = null
) {
    fun canContributeAt(now: Instant) = enabled && epoch != null && confirmationId != null &&
        confirmedAt != null && expiresAt != null && now >= confirmedAt && now < expiresAt
}

data class MusicMapAssignmentCandidate(val id: Uuid, val title: String)

enum class MusicMapError {
    INVALID_INPUT,
    FORBIDDEN,
    NOT_FOUND,
    CONFLICT,
    SESSION_ENDED,
    NETWORK,
    INVALID_RESPONSE,
    SERVER
}

class MusicMapException(val error: MusicMapError, cause: Throwable? = null) : Exception(error.name, cause)
