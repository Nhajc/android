package com.nhajc.android.data.network

import com.nhajc.android.data.datastore.AuthTokens
import com.nhajc.android.data.datastore.SessionDataStore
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
        val request = tokens?.let { chain.request().withTokens(it) } ?: chain.request()
        return chain.proceed(request)
    }
}

@Singleton
class TokenAuthenticator @Inject constructor(private val session: SessionDataStore, private val authApi: AuthApi) :
    Authenticator {
    private val lock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        val sent = response.request.tag(AuthTokens::class.java) ?: return null
        if (response.request.header("Authorization") == null || response.priorResponse != null) return null

        synchronized(lock) {
            val current = runBlocking { session.tokens.first() } ?: return null
            // A request from an earlier login must never be retried as another account/session.
            if (current.sessionId != sent.sessionId) return null
            if (current.accessToken != sent.accessToken) return response.request.withTokens(current)

            return try {
                val replacement = runBlocking {
                    val result = authApi.refresh(RefreshTokenRequest(current.refreshToken))
                    val updated = current.copy(accessToken = result.accessToken, refreshToken = result.refreshToken)
                    updated.takeIf { session.replaceTokens(current, it) }
                } ?: return null
                response.request.withTokens(replacement)
            } catch (exception: HttpException) {
                if (exception.code() == 401) runBlocking { session.clearTokensIfUnchanged(current) }
                null
            } catch (exception: IOException) {
                null
            }
        }
    }
}

private fun Request.withTokens(tokens: AuthTokens): Request = newBuilder()
    .header("Authorization", "Bearer ${tokens.accessToken}")
    .tag(AuthTokens::class.java, tokens)
    .build()
