package com.nhajc.android.data.network

import com.nhajc.android.data.network.model.TypedItemResponse
import com.nhajc.android.data.network.model.UnknownItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule

internal val networkJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    serializersModule = SerializersModule {
        polymorphicDefaultDeserializer(TypedItemResponse::class) { UnknownItem.serializer() }
    }
}
