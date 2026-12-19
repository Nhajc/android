package com.nhajc.android.data.database.model

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import kotlin.time.Instant
import kotlin.uuid.Uuid

@Entity(tableName = "MusicMapOutbox")
data class MusicMapEventEntity(
    @PrimaryKey val id: Uuid,
    val ownerId: Uuid,
    val songId: Uuid,
    val confirmationId: Uuid,
    val epoch: Uuid,
    val startedAt: Instant,
    val createdAt: Instant
)
