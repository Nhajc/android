package com.nhajc.android.data.model

import kotlinx.serialization.Serializable

@Serializable
data class Slice<T>(val content: List<T>, val hasNext: Boolean)
