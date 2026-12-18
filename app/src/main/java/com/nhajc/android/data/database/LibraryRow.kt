package com.nhajc.android.data.database

import kotlin.time.Instant
import kotlin.uuid.Uuid

data class LibraryRow(val id: Uuid, val updatedAt: Instant?, val membership: Instant?, val artworkUrl: String?)
