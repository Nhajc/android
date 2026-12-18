package com.nhajc.android.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nhajc.android.data.model.AppError
import com.nhajc.android.data.model.AppException
import com.nhajc.android.data.model.User
import com.nhajc.android.data.model.UserRole
import java.io.IOException
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(name = "session")

data class AuthTokens(
    val accessToken: String,
    val refreshToken: String,
    val sessionId: String = Uuid.random().toString()
) {
    override fun toString(): String = "AuthTokens(redacted)"
}

class SessionDataStore(private val dataStore: DataStore<Preferences>) {
    internal val accountMutex = Mutex()
    private val accessTokenKey = stringPreferencesKey("access_token")
    private val refreshTokenKey = stringPreferencesKey("refresh_token")
    private val sessionIdKey = stringPreferencesKey("auth_session_id")
    private val userIdKey = stringPreferencesKey("user_id")
    private val usernameKey = stringPreferencesKey("username")
    private val emailKey = stringPreferencesKey("email")
    private val roleKey = stringPreferencesKey("role")
    private val avatarUrlKey = stringPreferencesKey("avatar_url")

    private val preferences: Flow<Preferences> = dataStore.data.catch { exception ->
        if (exception is IOException) {
            emit(emptyPreferences())
        } else {
            throw exception
        }
    }

    val tokens: Flow<AuthTokens?> = preferences.map { it.readTokens() }

    internal val activeAccountId: Flow<Uuid?> = preferences.map { values ->
        if (values[accessTokenKey] == null || values[refreshTokenKey] == null) {
            null
        } else {
            values[userIdKey]?.let(Uuid::parse)
        }
    }.distinctUntilChanged()

    val user: Flow<User?> = preferences.map { values ->
        val id = values[userIdKey]
        val username = values[usernameKey]
        val email = values[emailKey]

        if (id == null || username == null || email == null) {
            null
        } else {
            User(
                id = Uuid.parse(id),
                username = username,
                email = email,
                role = UserRole.entries.firstOrNull { it.name == values[roleKey] } ?: UserRole.USER,
                avatarUrl = values[avatarUrlKey]
            )
        }
    }

    internal suspend fun <T> withAccount(block: suspend (Uuid) -> T): T = accountMutex.withLock {
        val actor = user.first()?.id
        if (actor == null || tokens.first() == null) throw AppException(AppError.SESSION_ENDED)
        block(actor)
    }

    suspend fun save(tokens: AuthTokens, user: User) {
        dataStore.edit { values ->
            values.putTokens(tokens)
            values.putUser(user)
        }
    }

    internal suspend fun replaceTokens(expected: AuthTokens, replacement: AuthTokens): Boolean {
        var replaced = false
        dataStore.edit { values ->
            if (values.readTokens() == expected) {
                values.putTokens(replacement)
                replaced = true
            }
        }
        return replaced
    }

    internal suspend fun clearTokensIfUnchanged(expected: AuthTokens) {
        dataStore.edit { values ->
            if (values.readTokens() == expected) values.removeTokens()
        }
    }

    suspend fun saveUser(user: User) {
        dataStore.edit { values ->
            values.putUser(user)
        }
    }

    suspend fun clearTokens() {
        dataStore.edit { values ->
            values.removeTokens()
        }
    }

    private fun MutablePreferences.putTokens(tokens: AuthTokens) {
        this[accessTokenKey] = tokens.accessToken
        this[refreshTokenKey] = tokens.refreshToken
        this[sessionIdKey] = tokens.sessionId
    }

    private fun Preferences.readTokens(): AuthTokens? {
        val access = this[accessTokenKey] ?: return null
        val refresh = this[refreshTokenKey] ?: return null
        // Existing installs have no session ID; this stable fallback survives token rotation.
        return AuthTokens(access, refresh, this[sessionIdKey] ?: refresh)
    }

    private fun MutablePreferences.removeTokens() {
        remove(accessTokenKey)
        remove(refreshTokenKey)
        remove(sessionIdKey)
    }

    private fun MutablePreferences.putUser(user: User) {
        this[userIdKey] = user.id.toString()
        this[usernameKey] = user.username
        this[emailKey] = user.email
        this[roleKey] = user.role.name

        if (user.avatarUrl == null) {
            remove(avatarUrlKey)
        } else {
            this[avatarUrlKey] = user.avatarUrl
        }
    }
}
