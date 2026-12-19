package com.nhajc.android.data.network

import java.io.IOException
import kotlinx.serialization.SerializationException
import retrofit2.HttpException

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
