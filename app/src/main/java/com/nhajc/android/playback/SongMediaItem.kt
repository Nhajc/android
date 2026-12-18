package com.nhajc.android.playback

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import com.nhajc.android.BuildConfig
import com.nhajc.android.data.model.AudioQuality
import com.nhajc.android.data.model.PlaySource
import com.nhajc.android.data.model.PlaySourceType
import com.nhajc.android.data.model.Song
import kotlin.uuid.Uuid

@OptIn(UnstableApi::class)
fun Song.asMediaItem(quality: AudioQuality): MediaItem {
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artists.joinToString(", ") { it.name })
        .setAlbumTitle(releaseTitle)
        .setArtworkUri(coverUrl?.toUri())
        .setIsPlayable(true)
        .setIsBrowsable(false)
        .build()

    val builder = MediaItem.Builder()
        .setMediaId(id.toString())
        .setMediaMetadata(metadata)

    val fileQuality = fileQuality

    if (isDownloaded && fileQuality != null) {
        builder.setUri(audioUrl(id, fileQuality))
        builder.setCustomCacheKey(downloadId(id, fileQuality))
    } else {
        builder.setUri(audioUrl(id, quality))
    }

    return builder.build()
}

fun audioUrl(songId: Uuid, quality: AudioQuality): String =
    "${BuildConfig.BASE_URL}songs/$songId/audio/${quality.name.lowercase()}"

fun downloadId(songId: Uuid, quality: AudioQuality): String = "$songId/${quality.name}"

internal data class PlaybackEntry(val id: String, val actor: Uuid, val source: PlaySource?, val continuing: Boolean)

internal fun MediaItem.playbackEntry(): PlaybackEntry? {
    val extras = requestMetadata.extras ?: return null
    val entryId = extras.getString("entryId") ?: return null
    val actor = extras.getString("actor")?.let(Uuid::parseOrNull) ?: return null
    val sourceTypeName = extras.getString("sourceType")
    val sourceType = PlaySourceType.entries.firstOrNull { it.name == sourceTypeName }
    val sourceId = extras.getString("sourceId")?.let(Uuid::parseOrNull)
    val source = if (sourceType != null && sourceId != null) PlaySource(sourceType, sourceId) else null
    return PlaybackEntry(entryId, actor, source, extras.getBoolean("continuing"))
}

@OptIn(UnstableApi::class)
internal fun List<MediaItem>.withPlaybackContext(
    actor: Uuid,
    source: PlaySource?,
    continuingIndex: Int? = null
): List<MediaItem> = mapIndexed { index, item ->
    val extras = Bundle().apply {
        putString("entryId", Uuid.random().toString())
        putString("actor", actor.toString())
        putString("sourceType", source?.type?.name)
        putString("sourceId", source?.id?.toString())
        putBoolean("continuing", continuingIndex == index)
    }
    val builder = item.buildUpon()
    // Downloads use their original request URI and cache key.
    val config = item.localConfiguration
    if (source != null && config != null && config.customCacheKey == null) {
        builder.setUri(
            config.uri.buildUpon()
                .appendQueryParameter("sourceType", source.type.name)
                .appendQueryParameter("sourceId", source.id.toString())
                .build()
        )
    }
    builder
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setExtras(extras).build())
        .build()
}
