package com.nhajc.android.data.database.model

import kotlin.time.Instant
import kotlin.uuid.Uuid

data class SyncRow(val id: Uuid, val updatedAt: Instant?, val savedAt: Instant?, val artworkUrl: String?)
