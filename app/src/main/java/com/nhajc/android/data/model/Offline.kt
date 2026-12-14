package com.nhajc.android.data.model

import kotlin.uuid.Uuid

enum class OfflineStatus { QUEUED, DOWNLOADING, COMPLETED, FAILED, PAUSED, REMOVING }

data class OfflineItem(
    val requestId: String,
    val songId: Uuid,
    val title: String,
    val quality: String,
    val status: OfflineStatus,
    val percent: Int
)
