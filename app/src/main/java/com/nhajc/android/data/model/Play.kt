package com.nhajc.android.data.model

import kotlin.uuid.Uuid

enum class PlaySourceType { RELEASE, PLAYLIST }

data class PlaySource(val type: PlaySourceType, val id: Uuid)
