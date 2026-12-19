package com.nhajc.android.data.model

import kotlin.uuid.Uuid

enum class CollectionType { RELEASE, PLAYLIST }

data class QueuedSong(
    val position: Int,
    val song: Song,
    val collectionType: CollectionType? = null,
    val collectionId: Uuid? = null
) {
    init {
        require((collectionType == null) == (collectionId == null))
    }
}

data class QueueState(val position: Int = 0, val songElapsedMs: Long = 0, val hasStarted: Boolean = false)

data class Queue(val songs: List<QueuedSong>, val state: QueueState)
