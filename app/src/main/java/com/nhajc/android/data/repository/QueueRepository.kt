package com.nhajc.android.data.repository

import androidx.room3.withWriteTransaction
import com.nhajc.android.data.database.AppDatabase
import com.nhajc.android.data.database.model.ArtistEntity
import com.nhajc.android.data.database.model.QueueItemEntity
import com.nhajc.android.data.database.model.SongArtistCrossRef
import com.nhajc.android.data.database.model.SongInfo
import com.nhajc.android.data.database.model.asModel
import com.nhajc.android.data.model.PlaySource
import com.nhajc.android.data.model.QueuePosition
import com.nhajc.android.data.model.SavedQueue
import com.nhajc.android.data.model.Song
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

@Singleton
class QueueRepository @Inject constructor(
    private val database: AppDatabase,
    private val settingsRepository: SettingsRepository
) {
    private val queueDao = database.queueDao()

    fun observeSongs() = queueDao.observeSongs().map { rows -> rows.map { it.asModel() } }

    suspend fun replace(songs: List<Song>, source: PlaySource?) {
        val items = songs.mapIndexed { position, song ->
            QueueItemEntity(position, song.id, source?.type, source?.id)
        }

        database.withWriteTransaction {
            database.cacheSongsIfMissing(songs)
            queueDao.replace(items)
        }
    }

    suspend fun savePosition(position: QueuePosition) {
        settingsRepository.setQueuePosition(position)
    }

    suspend fun songs(): List<Song> = observeSongs().first()

    suspend fun saved(): SavedQueue {
        val songs = songs()
        val item = queueDao.firstItem()
        val source = if (item?.sourceId != null && item.sourceType != null) {
            PlaySource(item.sourceType, item.sourceId)
        } else {
            null
        }
        val position = settingsRepository.queuePosition.first()
        return SavedQueue(songs, position, source)
    }
}

// Call inside the transaction that stores the song's new membership or queue entry.
internal suspend fun AppDatabase.cacheSongsIfMissing(songs: List<Song>) {
    val artists = mutableListOf<ArtistEntity>()
    val credits = mutableListOf<SongArtistCrossRef>()

    for (song in songs) {
        for ((position, artist) in song.artists.withIndex()) {
            artists += ArtistEntity(
                id = artist.id,
                name = artist.name,
                searchName = searchText(artist.name),
                avatarUrl = artist.avatarUrl,
                lastActivityAt = null
            )
            credits += SongArtistCrossRef(song.id, artist.id, position)
        }
    }

    artistDao().insertIfMissing(artists)
    songDao().insertIfMissing(songs.map { it.asInfo() })
    songDao().insertArtistsIfMissing(credits)
}

internal fun Song.asInfo() = SongInfo(
    id = id,
    releaseId = releaseId,
    releaseTitle = releaseTitle,
    coverUrl = coverUrl,
    title = title,
    searchTitle = searchText(title),
    trackNumber = trackNumber,
    durationSeconds = durationSeconds,
    lastActivityAt = lastActivityAt,
    favoritedAt = favoritedAt
)
