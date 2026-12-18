package com.nhajc.android.data.network.model

import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.serialization.Serializable

@Serializable
data class MusicRegionResponse(
    val code: String,
    val name: String,
    val centerLat: Double,
    val centerLon: Double,
    val west: Double,
    val south: Double,
    val east: Double,
    val north: Double
)

@Serializable
data class MusicCatalogResponse(val version: String, val regions: List<MusicRegionResponse>)

@Serializable
data class MusicRegionStatusResponse(val code: String, val intensity: Int, val dataStatus: String)

@Serializable
data class MusicOverviewResponse(
    val version: String,
    val snapshotId: Uuid?,
    val asOf: Instant?,
    val period: Int,
    val stale: Boolean,
    val regions: List<MusicRegionStatusResponse>
)

@Serializable
data class MusicArtistResponse(val id: Uuid, val name: String, val avatarUrl: String?)

@Serializable
data class MusicArtistLinkResponse(
    val linkId: Uuid,
    val artist: MusicArtistResponse,
    val kind: String,
    val note: String
)

@Serializable
data class MusicPlaylistResponse(val id: Uuid, val title: String, val coverUrl: String?, val owner: String)

@Serializable
data class MusicSongResponse(
    val id: Uuid,
    val title: String,
    val trackNumber: Int,
    val durationSeconds: Int,
    val artists: List<MusicArtistResponse>,
    val releaseId: Uuid,
    val releaseTitle: String,
    val coverUrl: String?
)

@Serializable
data class MusicDetailResponse(
    val region: MusicRegionResponse,
    val snapshotId: Uuid?,
    val asOf: Instant?,
    val period: Int,
    val stale: Boolean,
    val dataStatus: String,
    val intensity: Int,
    val songs: List<MusicSongResponse>,
    val artists: List<MusicArtistLinkResponse>,
    val playlists: List<MusicPlaylistResponse>
)

@Serializable
data class MusicPreferencesResponse(
    val enabled: Boolean = false,
    val epoch: Uuid? = null,
    val confirmationId: Uuid? = null,
    val regionCode: String? = null,
    val confirmedAt: Instant? = null,
    val expiresAt: Instant? = null
)

@Serializable
data class MusicPreferencesRequest(val enabled: Boolean, val regionCode: String? = null)

@Serializable
data class MusicListenRequest(
    val id: Uuid,
    val songId: Uuid,
    val confirmationId: Uuid,
    val epoch: Uuid,
    val startedAt: Instant,
    val elapsedMs: Long
)

@Serializable
data class MusicListenBatch(val events: List<MusicListenRequest>)

@Serializable
data class MusicListenResult(val id: Uuid, val status: String)

@Serializable
data class MusicBatchResponse(val results: List<MusicListenResult>)

@Serializable
data class MusicCandidateResponse(val id: Uuid, val title: String, val imageUrl: String?)

@Serializable
data class MusicArtistAssignment(val artistId: Uuid, val kind: String, val note: String)

@Serializable
data class MusicPlaylistAssignments(val playlistIds: List<Uuid>)
