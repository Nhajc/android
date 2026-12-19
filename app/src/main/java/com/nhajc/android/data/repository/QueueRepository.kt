package com.nhajc.android.data.repository

import androidx.room3.withWriteTransaction
import com.nhajc.android.data.database.AppDatabase
import com.nhajc.android.data.database.model.ArtistEntity
import com.nhajc.android.data.database.model.QueuedSongEntity
import com.nhajc.android.data.database.model.SongArtistCrossRef
import com.nhajc.android.data.database.model.SongInfo
import com.nhajc.android.data.database.model.asModel
import com.nhajc.android.data.datastore.QueueDataStore
import com.nhajc.android.data.model.CollectionType
import com.nhajc.android.data.model.Queue
import com.nhajc.android.data.model.QueueState
import com.nhajc.android.data.model.QueuedSong
import com.nhajc.android.data.model.Song
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

@Singleton
class QueueRepository @Inject constructor(
    private val database: AppDatabase,
    private val queueDataStore: QueueDataStore
) {
    private val queueDao = database.queueDao()

    fun observeSongs() = queueDao.observeSongs().map { rows -> rows.map { it.asModel() } }

    suspend fun replace(songs: List<Song>, collectionType: CollectionType? = null, collectionId: Uuid? = null) {
        require((collectionType == null) == (collectionId == null))
        val items = songs.mapIndexed { position, song ->
            QueuedSongEntity(position, song.id, collectionType, collectionId)
        }

        database.withWriteTransaction {
            database.cacheSongsIfMissing(songs)
            queueDao.replace(items)
        }
    }

    suspend fun saveState(state: QueueState) {
        queueDataStore.setState(state)
    }

    suspend fun songs(): List<QueuedSong> = observeSongs().first()

    suspend fun getQueue(): Queue = Queue(songs(), queueDataStore.getState())
}

// Call inside the transaction that stores the song's new membership or queue entry.
suspend fun AppDatabase.cacheSongsIfMissing(songs: List<Song>) {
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

private fun Song.asInfo() = SongInfo(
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
