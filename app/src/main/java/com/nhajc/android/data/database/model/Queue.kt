package com.nhajc.android.data.database.model

import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import com.nhajc.android.data.model.CollectionType
import com.nhajc.android.data.model.QueuedSong
import kotlin.uuid.Uuid

@Entity(
    tableName = "QueuedSongs",
    foreignKeys = [
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["id"],
            childColumns = ["songId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["songId"])]
)
data class QueuedSongEntity(
    @PrimaryKey val position: Int,
    val songId: Uuid,
    val collectionType: CollectionType? = null,
    val collectionId: Uuid? = null
)

data class QueuedSongWithArtists(
    @Embedded val song: SongWithArtists,
    val position: Int,
    val collectionType: CollectionType?,
    val collectionId: Uuid?
)

fun QueuedSongWithArtists.asModel() = QueuedSong(position, song.asModel(), collectionType, collectionId)
