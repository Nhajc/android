package com.nhajc.android.data.network

import com.nhajc.android.data.datastore.SessionDataStore
import com.nhajc.android.data.model.SessionTokens
import com.nhajc.android.data.network.model.RefreshTokenRequest
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import retrofit2.HttpException

class TokenInterceptor @Inject constructor(private val session: SessionDataStore) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val tokens = runBlocking { session.tokens.first() }
        val request = tokens?.let { chain.request().withSessionTokens(it) } ?: chain.request()
        return chain.proceed(request)
    }
}

@Singleton
class TokenAuthenticator @Inject constructor(private val session: SessionDataStore, private val authApi: AuthApi) :
    Authenticator {
    private val lock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        val sent = response.request.tag(SessionTokens::class.java) ?: return null
        if (response.request.header("Authorization") == null || response.priorResponse != null) return null

        synchronized(lock) {
            val current = runBlocking { session.tokens.first() } ?: return null
            // A request from an earlier login must never be retried as another account/session.
            if (current.sessionId != sent.sessionId) return null
            if (current.accessToken != sent.accessToken) return response.request.withSessionTokens(current)

            return try {
                val replacement = runBlocking {
                    val result = authApi.refresh(RefreshTokenRequest(current.refreshToken))
                    val updated = current.copy(accessToken = result.accessToken, refreshToken = result.refreshToken)
                    updated.takeIf { session.updateTokens(current, it) }
                } ?: return null
                response.request.withSessionTokens(replacement)
            } catch (exception: HttpException) {
                if (exception.code() == 401) runBlocking { session.clearSession(current) }
                null
            } catch (exception: IOException) {
                null
            }
        }
    }
}

fun Request.withSessionTokens(tokens: SessionTokens): Request = newBuilder()
    .header("Authorization", "Bearer ${tokens.accessToken}")
    .tag(SessionTokens::class.java, tokens)
    .build()
