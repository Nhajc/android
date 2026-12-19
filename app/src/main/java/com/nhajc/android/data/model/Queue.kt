package com.nhajc.android.data.model

data class SavedQueue(val songs: List<Song>, val state: QueueState, val source: PlaySource?)

data class QueueState(val position: Int = 0, val songElapsedMs: Long = 0, val hasStarted: Boolean = false)
