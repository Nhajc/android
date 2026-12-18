package com.nhajc.android.data.network.model

import kotlinx.serialization.Serializable

@Serializable
sealed interface TypedItemResponse

@Serializable
data object UnknownItem : TypedItemResponse
