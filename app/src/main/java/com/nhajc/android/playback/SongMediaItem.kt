package com.nhajc.android.playback

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import com.nhajc.android.BuildConfig
import com.nhajc.android.data.model.AudioQuality
import com.nhajc.android.data.model.CollectionType
import com.nhajc.android.data.model.Queue
import com.nhajc.android.data.model.QueuedSong
import com.nhajc.android.data.model.Song
import kotlin.uuid.Uuid

@OptIn(UnstableApi::class)
fun Song.asMediaMetadata(): MediaMetadata = MediaMetadata.Builder()
    .setTitle(title)
    .setArtist(artists.joinToString(", ") { it.name })
    .setAlbumTitle(releaseTitle)
    .setArtworkUri(coverUrl?.toUri())
    .setIsPlayable(true)
    .setIsBrowsable(false)
    .build()

@OptIn(UnstableApi::class)
fun QueuedSong.asMediaItem(actor: Uuid, quality: AudioQuality, continuing: Boolean = false): MediaItem {
    val extras = Bundle().apply {
        putString("entryId", Uuid.random().toString())
        putString("actor", actor.toString())
        putInt("position", position)
        putBoolean("continuing", continuing)
        putString("collectionType", collectionType?.name)
        putString("collectionId", collectionId?.toString())
    }
    val builder = MediaItem.Builder()
        .setMediaId(song.id.toString())
        .setMediaMetadata(song.asMediaMetadata())
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setExtras(extras).build())

    val fileQuality = song.fileQuality
    if (song.isDownloaded && fileQuality != null) {
        // Downloads use their original request URI and cache key.
        builder.setUri(audioUrl(song.id, fileQuality))
        builder.setCustomCacheKey(downloadId(song.id, fileQuality))
    } else {
        val uri = audioUrl(song.id, quality).toUri().buildUpon()
        if (collectionType != null && collectionId != null) {
            uri.appendQueryParameter("sourceType", collectionType.name)
                .appendQueryParameter("sourceId", collectionId.toString())
        }
        builder.setUri(uri.build())
    }
    return builder.build()
}

@OptIn(UnstableApi::class)
fun Queue.asMediaItemsWithStartPosition(actor: Uuid, quality: AudioQuality): MediaItemsWithStartPosition {
    // Room positions can have gaps after a song is removed. The player needs a contiguous index.
    val savedIndex = songs.indexOfFirst { it.position >= state.position }
    val startIndex = if (savedIndex == -1) songs.lastIndex else savedIndex
    val sameSong = songs.getOrNull(startIndex)?.position == state.position
    val continuing = sameSong && state.hasStarted
    val startPositionMs = if (sameSong) state.songElapsedMs.coerceAtLeast(0L) else 0L

    val items = songs.mapIndexed { index, item -> item.asMediaItem(actor, quality, continuing && index == startIndex) }
    return MediaItemsWithStartPosition(items, startIndex, startPositionMs)
}

fun audioUrl(songId: Uuid, quality: AudioQuality): String =
    "${BuildConfig.BASE_URL}songs/$songId/audio/${quality.name.lowercase()}"

fun downloadId(songId: Uuid, quality: AudioQuality): String = "$songId/${quality.name}"

data class PlaybackEntry(
    val id: String,
    val actor: Uuid,
    val position: Int,
    val collectionType: CollectionType?,
    val collectionId: Uuid?,
    val continuing: Boolean
)

fun MediaItem.playbackEntry(): PlaybackEntry? {
    val extras = requestMetadata.extras ?: return null
    val entryId = extras.getString("entryId") ?: return null
    val actor = extras.getString("actor")?.let(Uuid::parseOrNull) ?: return null
    val position = extras.getInt("position", -1)
    if (position < 0) return null
    val typeName = extras.getString("collectionType")
    val type = CollectionType.entries.firstOrNull { it.name == typeName }
    val id = extras.getString("collectionId")?.let(Uuid::parseOrNull)
    if ((type == null) != (id == null)) return null
    return PlaybackEntry(entryId, actor, position, type, id, extras.getBoolean("continuing"))
}
