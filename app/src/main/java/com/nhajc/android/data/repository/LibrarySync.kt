package com.nhajc.android.data.repository

import com.nhajc.android.data.database.AppDatabase
import com.nhajc.android.data.database.LibraryRow
import com.nhajc.android.data.database.model.ArtistEntity
import com.nhajc.android.data.database.model.PlaylistInfo
import com.nhajc.android.data.database.model.PlaylistSongCrossRef
import com.nhajc.android.data.database.model.ReleaseArtistCrossRef
import com.nhajc.android.data.database.model.ReleaseInfo
import com.nhajc.android.data.database.model.SongArtistCrossRef
import com.nhajc.android.data.database.model.SongInfo
import com.nhajc.android.data.network.model.ArtistSummaryResponse
import com.nhajc.android.data.network.model.ReleaseSummaryResponse
import com.nhajc.android.data.network.model.SyncRequest
import com.nhajc.android.data.network.model.SyncResponse
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.time.toKotlinInstant
import kotlin.uuid.Uuid
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal suspend fun AppDatabase.librarySnapshot() = LibrarySnapshot(
    releaseDao().releasesForSync(),
    playlistDao().playlistsForSync(),
    artistDao().artistsForSync(),
    songDao().songsForSync()
)

internal suspend fun AppDatabase.applySync(data: SyncResponse): Set<Uuid> {
    val releaseDao = releaseDao()
    val playlistDao = playlistDao()
    val artistDao = artistDao()
    val songDao = songDao()
    val discography = data.artists.flatMap { it.releases }.distinctBy { it.id }
    val embeddedSongs = data.playlists.flatMap { it.songs }
    val artistCards = data.releases.flatMap { it.artists + it.songs.flatMap { song -> song.artists } } +
        discography.flatMap { it.artists } + (embeddedSongs + data.songs).flatMap { it.artists }
    val followed = data.artists.map {
        ArtistSummaryResponse(it.id, it.name, it.avatarUrl, it.lastActivityAt, it.updatedAt, it.followedAt).asEntity()
    }
    storeArtists(artistCards.map { it.asEntity() }, followed)
    userDao().upsert(data.playlists.map { it.owner.asEntity() }.distinctBy { it.id })
    storeReleases(discography.map { it.asInfo() }, data.releases.map { it.asInfo() })
    storePlaylists(data.playlists.map { it.asInfo() })
    val releaseTracks = data.releases.flatMap { release -> release.songs.map { song -> song.asInfo(release) } }
    val songInfos = (releaseTracks + embeddedSongs.map { it.asInfo() } + data.songs.map { it.asInfo() })
        .associateBy { it.id }
    storeSongs(songInfos.values.toList())

    for (release in discography) releaseDao.replaceArtists(release.id, release.credits())
    for (release in data.releases) {
        releaseDao.replaceArtists(
            release.id,
            release.artists.mapIndexed { index, artist ->
                ReleaseArtistCrossRef(release.id, artist.id, index)
            }
        )
        for (song in release.songs) replaceSongCredits(song.id, song.artists)
    }
    for (song in embeddedSongs + data.songs) replaceSongCredits(song.id, song.artists)
    for (playlist in data.playlists) {
        playlistDao.setRemoteRemoved(playlist.id, false)
        playlistDao.replaceSongs(
            playlist.id,
            playlist.songs.mapIndexed { index, song ->
                PlaylistSongCrossRef(playlist.id, song.id, index)
            }
        )
    }
    for (artist in data.artists) {
        releaseDao.removeStaleDiscographyCredits(artist.id, artist.releases.map { it.id })
    }

    for (id in data.unsavedReleaseIds) releaseDao.clearMembership(id)
    for (id in data.unsavedPlaylistIds) {
        playlistDao.clearMembership(id)
        playlistDao.setRemoteRemoved(id, false)
    }
    for (id in data.unfollowedArtistIds) artistDao.clearMembership(id)
    for (id in data.unfavoritedSongIds) songDao.clearMembership(id)
    for (id in data.unavailablePlaylistIds) playlistDao.setRemoteRemoved(id, true)
    for (id in data.unavailableArtistIds) artistDao.delete(id)

    val removed = data.unavailableSongIds.toMutableSet()
    // The admin API can delete tracks but cannot move them between releases.
    for (release in data.releases) {
        val currentIds = release.songs.mapTo(HashSet()) { it.id }
        removed.addAll(songDao.songIdsForRelease(release.id).filterNot { it in currentIds })
    }
    for (id in data.unavailableReleaseIds) {
        removed.addAll(songDao.songIdsForRelease(id))
        releaseDao.delete(id)
    }
    removed.chunked(500).forEach { songDao.deleteByIds(it) }
    playlistDao.deleteUnusedPlaylists()
    songDao.deleteUnusedSongs()
    releaseDao.deleteUnusedReleases()
    artistDao.deleteUnusedArtists()
    userDao().deleteUnusedUsers()
    return removed
}

private suspend fun AppDatabase.replaceSongCredits(id: Uuid, artists: List<ArtistSummaryResponse>) {
    songDao().replaceArtists(id, artists.mapIndexed { index, artist -> SongArtistCrossRef(id, artist.id, index) })
}

internal suspend fun AppDatabase.storeArtists(cards: List<ArtistEntity>, details: List<ArtistEntity> = emptyList()) {
    val values = (cards + details).associateBy { it.id }
    val full = details.mapTo(HashSet()) { it.id }
    val dao = artistDao()
    val existing = values.keys.chunked(500).flatMap { dao.existing(it) }.associateBy { it.id }
    dao.upsert(
        values.values.map { value ->
            val old = existing[value.id]
            value.copy(
                updatedAt = value.updatedAt.takeIf { value.id in full || it == old?.updatedAt },
                lastActivityAt = recent(value.followedAt, value.lastActivityAt, old?.followedAt, old?.lastActivityAt)
            )
        }
    )
}

internal suspend fun AppDatabase.storeReleases(cards: List<ReleaseInfo>, details: List<ReleaseInfo> = emptyList()) {
    val values = (cards + details).associateBy { it.id }
    val full = details.mapTo(HashSet()) { it.id }
    val dao = releaseDao()
    val existing = values.keys.chunked(500).flatMap { dao.existing(it) }.associate { it.info.id to it.info }
    dao.upsertFromServer(
        values.values.map { value ->
            val old = existing[value.id]
            value.copy(
                updatedAt = value.updatedAt.takeIf { value.id in full || it == old?.updatedAt },
                lastActivityAt = recent(value.savedAt, value.lastActivityAt, old?.savedAt, old?.lastActivityAt)
            )
        }
    )
}

internal suspend fun AppDatabase.storePlaylists(values: List<PlaylistInfo>) {
    val dao = playlistDao()
    val existing = values.map { it.id }.chunked(500).flatMap { dao.existing(it) }.associate { it.info.id to it.info }
    dao.upsertFromServer(
        values.map { value ->
            val old = existing[value.id]
            value.copy(lastActivityAt = recent(value.savedAt, value.lastActivityAt, old?.savedAt, old?.lastActivityAt))
        }
    )
}

internal suspend fun AppDatabase.storeSongs(values: List<SongInfo>) {
    val dao = songDao()
    val existing = values.map { it.id }.chunked(500).flatMap { dao.existing(it) }.associate { it.info.id to it.info }
    dao.upsertFromServer(
        values.map { value ->
            val old = existing[value.id]
            value.copy(
                lastActivityAt = recent(value.favoritedAt, value.lastActivityAt, old?.favoritedAt, old?.lastActivityAt)
            )
        }
    )
}

internal fun recent(joined: Instant?, observed: Instant?, previousJoin: Instant?, previous: Instant?): Instant? {
    if (joined == null) return null
    val server = maxOf(joined, observed ?: joined)
    return if (previousJoin != null && previous != null && previous > previousJoin) {
        maxOf(server, previous)
    } else {
        server
    }
}

internal data class LibrarySnapshot(
    val releases: List<LibraryRow>,
    val playlists: List<LibraryRow>,
    val artists: List<LibraryRow>,
    val songs: List<LibraryRow>
) {
    fun request(now: Instant = Clock.System.now()): SyncRequest {
        val expired = mutableMapOf<String, Boolean>()

        fun versions(rows: List<LibraryRow>): Map<Uuid, Instant?> = rows.associate { row ->
            val needsArtwork =
                row.artworkUrl?.let { url -> expired.getOrPut(url) { artworkExpired(url, now) } } ?: false
            row.id to row.updatedAt.takeUnless { needsArtwork }
        }
        return SyncRequest(
            versions(releases),
            versions(playlists),
            versions(artists),
            versions(songs.filter { it.membership != null }),
            versions(songs.filter { it.membership == null })
        )
    }
}

private val signatureFormat = DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmssX")

private fun artworkExpired(url: String?, now: Instant): Boolean {
    val signed = url?.toHttpUrlOrNull() ?: return false
    val date = signed.queryParameter("X-Amz-Date") ?: return false
    val seconds = signed.queryParameter("X-Amz-Expires")?.toLongOrNull() ?: return false
    return runCatching {
        val expiry = OffsetDateTime.parse(date, signatureFormat).toInstant().plusSeconds(seconds)
        expiry.toKotlinInstant() <= now
    }.getOrDefault(false)
}

internal fun ReleaseSummaryResponse.asInfo() = ReleaseInfo(
    id, title, searchText(title), releaseType, releaseDate, coverUrl, lastActivityAt, updatedAt, savedAt, songCount
)

internal fun ReleaseSummaryResponse.credits() = artists.mapIndexed { position, artist ->
    ReleaseArtistCrossRef(id, artist.id, position)
}
