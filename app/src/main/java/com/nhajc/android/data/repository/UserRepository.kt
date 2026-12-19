package com.nhajc.android.data.repository

import android.content.Context
import android.net.Uri
import android.util.Log
import com.nhajc.android.data.database.AppDatabase
import com.nhajc.android.data.datastore.SessionDataStore
import com.nhajc.android.data.model.QueueState
import com.nhajc.android.data.model.SessionTokens
import com.nhajc.android.data.model.User
import com.nhajc.android.data.model.UserError
import com.nhajc.android.data.model.UserException
import com.nhajc.android.data.network.AuthApi
import com.nhajc.android.data.network.UserApi
import com.nhajc.android.data.network.model.AuthResponse
import com.nhajc.android.data.network.model.LoginRequest
import com.nhajc.android.data.network.model.ProfileRequest
import com.nhajc.android.data.network.model.RefreshTokenRequest
import com.nhajc.android.data.network.model.RegisterRequest
import com.nhajc.android.data.network.model.UserResponse
import com.nhajc.android.data.network.networkCall
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

private const val TAG = "UserRepository"

@Singleton
class UserRepository @Inject constructor(
    private val authApi: AuthApi,
    private val userApi: UserApi,
    private val session: AccountSession,
    private val sessionStore: SessionDataStore,
    private val database: AppDatabase,
    @ApplicationContext private val context: Context,
    private val downloads: DownloadRepository,
    private val artwork: OfflineArtwork,
    private val queue: QueueRepository
) {
    val activeAccountId = session.activeAccountId

    val isLoggedIn: Flow<Boolean> = activeAccountId.map { it != null }.distinctUntilChanged()

    val user: Flow<User?> = sessionStore.user

    suspend fun login(usernameOrEmail: String, password: String) {
        val response = call(unauthorized = UserError.INVALID_CREDENTIALS) {
            authApi.login(LoginRequest(usernameOrEmail, password))
        }

        start(response)
    }

    suspend fun register(username: String, email: String, password: String) {
        val response = call {
            authApi.register(RegisterRequest(username, email, password))
        }

        start(response)
    }

    suspend fun refreshUser() = session.withAccount(::sessionEnded) {
        val response = call { userApi.getMe() }

        sessionStore.updateUser(response.asModel())
    }

    suspend fun updateAvatar(uri: Uri?) = session.withAccount(::sessionEnded) {
        val avatar = if (uri == null) {
            null
        } else {
            readAvatar(uri)
        }

        val response = call(badRequest = UserError.INVALID_IMAGE) {
            userApi.updateMe(ProfileRequest, avatar)
        }

        sessionStore.updateUser(response.asModel())
    }

    suspend fun logout() = session.accountMutex.withLock<Unit> {
        val current = sessionStore.tokens.first()
        if (current != null) {
            try {
                call { authApi.logout(RefreshTokenRequest(current.refreshToken)) }
            } catch (exception: UserException) {
                Log.w(TAG, "Logout request failed, clearing the local session anyway", exception)
            }
        }
        sessionStore.clearSession()
    }

    private suspend fun start(response: AuthResponse) {
        val user = response.user.asModel()
        val tokens = SessionTokens(response.accessToken, response.refreshToken)
        try {
            session.start(user, tokens) { previousId ->
                artwork.clear(previousId)
                downloads.clearForAccountChange()
                database.clearAllTables()
                queue.saveState(QueueState())
            }
        } catch (exception: IOException) {
            throw UserException(UserError.SERVER, exception)
        }
    }

    private suspend fun readAvatar(uri: Uri): MultipartBody.Part = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val type = resolver.getType(uri) ?: throw UserException(UserError.INVALID_IMAGE)
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw UserException(UserError.INVALID_IMAGE)

        MultipartBody.Part.createFormData("file", "avatar", bytes.toRequestBody(type.toMediaType()))
    }

    private fun sessionEnded() = UserException(UserError.SESSION_ENDED)

    private suspend fun <T> call(
        unauthorized: UserError = UserError.SESSION_ENDED,
        badRequest: UserError = UserError.INVALID_INPUT,
        block: suspend () -> T
    ): T = networkCall(
        httpError = { error ->
            UserException(
                when (error.code()) {
                    400 -> badRequest
                    401 -> unauthorized
                    409 -> UserError.USER_EXISTS
                    413 -> UserError.INVALID_IMAGE
                    else -> UserError.SERVER
                },
                error
            )
        },
        networkError = { UserException(UserError.NETWORK, it) },
        serializationError = { UserException(UserError.INVALID_RESPONSE, it) },
        block = block
    )
}

private fun UserResponse.asModel() = User(
    id = id,
    username = username,
    email = email,
    role = role,
    avatarUrl = avatarUrl
)
