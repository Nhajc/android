package com.nhajc.android.data.network

import com.nhajc.android.data.network.model.TypedItemResponse
import com.nhajc.android.data.network.model.UnknownItem
import java.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import retrofit2.HttpException

val networkJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    serializersModule = SerializersModule {
        polymorphicDefaultDeserializer(TypedItemResponse::class) { UnknownItem.serializer() }
    }
}

/** Each repository keeps its business error mapping; cancellation and domain exceptions pass through. */
suspend fun <T> networkCall(
    httpError: (HttpException) -> Exception,
    networkError: (IOException) -> Exception,
    serializationError: (SerializationException) -> Exception,
    block: suspend () -> T
): T = try {
    block()
} catch (error: HttpException) {
    throw httpError(error)
} catch (error: SerializationException) {
    throw serializationError(error)
} catch (error: IOException) {
    throw networkError(error)
}
