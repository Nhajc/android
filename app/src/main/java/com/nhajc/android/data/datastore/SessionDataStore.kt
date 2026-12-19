package com.nhajc.android.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nhajc.android.data.model.SessionTokens
import com.nhajc.android.data.model.User
import com.nhajc.android.data.model.UserRole
import java.io.IOException
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class SessionDataStore(private val dataStore: DataStore<Preferences>) {
    private val accessTokenKey = stringPreferencesKey("access_token")
    private val refreshTokenKey = stringPreferencesKey("refresh_token")
    private val authSessionIdKey = stringPreferencesKey("auth_session_id")
    private val userIdKey = stringPreferencesKey("user_id")
    private val usernameKey = stringPreferencesKey("username")
    private val emailKey = stringPreferencesKey("email")
    private val roleKey = stringPreferencesKey("role")
    private val avatarUrlKey = stringPreferencesKey("avatar_url")

    private val preferences = dataStore.data.catch {
        if (it !is IOException) throw it
        emit(emptyPreferences())
    }

    val user: Flow<User?> = preferences.map { values ->
        val id = values.activeUserId() ?: return@map null
        val role = UserRole.entries.find { it.name == values[roleKey] } ?: UserRole.USER
        User(id, checkNotNull(values[usernameKey]), checkNotNull(values[emailKey]), role, values[avatarUrlKey])
    }.distinctUntilChanged()

    val tokens: Flow<SessionTokens?> = preferences.map { it.readTokens() }.distinctUntilChanged()

    suspend fun getUserId(): Uuid? {
        val id = dataStore.data.first()[userIdKey] ?: return null
        return Uuid.parseOrNull(id) ?: throw IOException("Invalid offline owner ID")
    }

    suspend fun saveSession(user: User, tokens: SessionTokens) {
        dataStore.edit { values ->
            values.putTokens(tokens)
            values.putUser(user)
        }
    }

    suspend fun updateUser(user: User) {
        dataStore.edit { values ->
            if (values.activeUserId() == user.id) values.putUser(user)
        }
    }

    suspend fun updateTokens(expected: SessionTokens, replacement: SessionTokens): Boolean {
        require(expected.sessionId == replacement.sessionId)
        var updated = false
        dataStore.edit { values ->
            if (values.readTokens() == expected) {
                values.putTokens(replacement)
                updated = true
            }
        }
        return updated
    }

    suspend fun clearSession(expected: SessionTokens? = null): Boolean {
        var cleared = false
        dataStore.edit { values ->
            if (expected == null || values.readTokens() == expected) {
                val owner = values[userIdKey]
                values.clear()
                if (owner != null) values[userIdKey] = owner
                cleared = true
            }
        }
        return cleared
    }

    private fun Preferences.activeUserId(): Uuid? {
        if (this[accessTokenKey].isNullOrBlank() || this[refreshTokenKey].isNullOrBlank()) return null
        if (this[usernameKey] == null || this[emailKey] == null) return null
        return this[userIdKey]?.let(Uuid::parseOrNull)
    }

    private fun Preferences.readTokens(): SessionTokens? {
        if (activeUserId() == null) return null
        val refresh = checkNotNull(this[refreshTokenKey])
        return SessionTokens(checkNotNull(this[accessTokenKey]), refresh, this[authSessionIdKey] ?: refresh)
    }

    private fun MutablePreferences.putTokens(tokens: SessionTokens) {
        this[accessTokenKey] = tokens.accessToken
        this[refreshTokenKey] = tokens.refreshToken
        this[authSessionIdKey] = tokens.sessionId
    }

    private fun MutablePreferences.putUser(user: User) {
        this[userIdKey] = user.id.toString()
        this[usernameKey] = user.username
        this[emailKey] = user.email
        this[roleKey] = user.role.name

        if (user.avatarUrl == null) remove(avatarUrlKey) else this[avatarUrlKey] = user.avatarUrl
    }
}
