package com.nhajc.android.data.network.model

import kotlin.uuid.Uuid
import kotlinx.serialization.Serializable

@Serializable
data class IdResponse(val id: Uuid)

@Serializable
data class ProblemDetail(val songIds: List<Uuid> = emptyList())
