package com.nhajc.android.data.repository

import com.nhajc.android.data.model.ArtistSummary
import com.nhajc.android.data.model.Playlist
import com.nhajc.android.data.model.Release
import com.nhajc.android.data.model.Song
import com.nhajc.android.data.model.UserSummary
import com.nhajc.android.data.network.model.ArtistSummaryResponse
import com.nhajc.android.data.network.model.PlaylistSummaryResponse
import com.nhajc.android.data.network.model.ReleaseSummaryResponse
import com.nhajc.android.data.network.model.SongResponse
import com.nhajc.android.data.network.model.UserSummaryResponse

fun ArtistSummaryResponse.asModel() = ArtistSummary(id, name, avatarUrl)

fun UserSummaryResponse.asModel() = UserSummary(id, username, avatarUrl)

fun SongResponse.asModel() = Song(
    id = id,
    title = title,
    trackNumber = trackNumber,
    durationSeconds = durationSeconds,
    artists = artists.map { it.asModel() },
    releaseId = releaseId,
    releaseTitle = releaseTitle,
    coverUrl = coverUrl,
    lastActivityAt = lastActivityAt,
    favoritedAt = favoritedAt
)

fun ReleaseSummaryResponse.asModel() = Release(
    id = id,
    title = title,
    releaseType = releaseType,
    releaseDate = releaseDate,
    coverUrl = coverUrl,
    artists = artists.map { it.asModel() },
    songCount = songCount,
    isSaved = savedAt != null
)

fun PlaylistSummaryResponse.asModel() = Playlist(
    id = id,
    title = title,
    coverUrl = coverUrl,
    isPrivate = isPrivate,
    owner = owner.asModel(),
    isSaved = savedAt != null,
    songCount = songCount
)
