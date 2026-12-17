package com.nhajc.android.data.network.model

import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.serialization.Serializable

@Serializable
data class SyncRequest(
    val releases: Map<Uuid, Instant?>,
    val playlists: Map<Uuid, Instant?>,
    val artists: Map<Uuid, Instant?>,
    val favoritedSongs: Map<Uuid, Instant?>,
    val downloadedSongs: Map<Uuid, Instant?>
)

@Serializable
data class SyncResponse(
    val releases: List<ReleaseResponse>,
    val playlists: List<PlaylistResponse>,
    val artists: List<ArtistResponse>,
    val songs: List<SongResponse>,
    val unsavedReleaseIds: List<Uuid>,
    val unsavedPlaylistIds: List<Uuid>,
    val unfollowedArtistIds: List<Uuid>,
    val unfavoritedSongIds: List<Uuid>,
    val unavailableReleaseIds: List<Uuid>,
    val unavailablePlaylistIds: List<Uuid>,
    val unavailableArtistIds: List<Uuid>,
    val unavailableSongIds: List<Uuid>
)
