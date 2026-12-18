package com.nhajc.android.data.network

import com.nhajc.android.data.model.AppError
import com.nhajc.android.data.model.AppException
import java.io.IOException
import kotlinx.serialization.SerializationException
import retrofit2.HttpException

/** Each repository keeps its business error mapping; cancellation and domain exceptions pass through. */
internal suspend fun <T> networkCall(
    httpError: (HttpException) -> Exception = { error ->
        AppException(
            when (error.code()) {
                400 -> AppError.INVALID_INPUT
                401 -> AppError.SESSION_ENDED
                403 -> AppError.FORBIDDEN
                404 -> AppError.NOT_FOUND
                else -> AppError.SERVER
            },
            error
        )
    },
    networkError: (IOException) -> Exception = { AppException(AppError.NETWORK, it) },
    serializationError: (SerializationException) -> Exception = { it },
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
