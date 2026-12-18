package com.nhajc.android.data.database.model

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import com.nhajc.android.data.model.PlaySourceType
import kotlin.uuid.Uuid

@Entity(
    tableName = "QueueItems",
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
data class QueueItemEntity(
    @PrimaryKey val position: Int,
    val songId: Uuid,
    val sourceType: PlaySourceType? = null,
    val sourceId: Uuid? = null
)
