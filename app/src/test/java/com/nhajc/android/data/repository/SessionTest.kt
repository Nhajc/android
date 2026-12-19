package com.nhajc.android.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nhajc.android.data.datastore.SessionDataStore
import com.nhajc.android.data.model.SessionTokens
import com.nhajc.android.data.model.User
import com.nhajc.android.data.model.UserRole
import com.nhajc.android.data.network.AuthApi
import com.nhajc.android.data.network.TokenAuthenticator
import com.nhajc.android.data.network.model.AuthResponse
import com.nhajc.android.data.network.model.LoginRequest
import com.nhajc.android.data.network.model.RefreshTokenRequest
import com.nhajc.android.data.network.model.RegisterRequest
import com.nhajc.android.data.network.model.UserResponse
import com.nhajc.android.data.network.withSessionTokens
import java.io.IOException
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.HttpException

class SessionTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val file by lazy { folder.root.resolve("session.preferences_pb") }
    private val preferences by lazy { PreferenceDataStoreFactory.create(scope = scope) { file } }
    private val store by lazy { SessionDataStore(preferences) }

    @After
    fun closeStore() {
        scope.cancel()
    }

    @Test
    fun readsLegacyPreferencesAndKeepsOnlyTheOwnerAfterLogout() = runBlocking {
        val saved = session("alice")
        preferences.edit { values ->
            values[stringPreferencesKey("user_id")] = saved.user.id.toString()
            values[stringPreferencesKey("username")] = saved.user.username
            values[stringPreferencesKey("email")] = saved.user.email
            values[stringPreferencesKey("role")] = saved.user.role.name
            values[stringPreferencesKey("avatar_url")] = requireNotNull(saved.user.avatarUrl)
            values[stringPreferencesKey("access_token")] = saved.tokens.accessToken
            values[stringPreferencesKey("refresh_token")] = saved.tokens.refreshToken
        }

        assertEquals(saved.user, store.user.first())
        assertEquals(saved.tokens.copy(sessionId = saved.tokens.refreshToken), store.tokens.first())

        preferences.edit { it.remove(stringPreferencesKey("refresh_token")) }
        assertNull(store.user.first())
        assertNull(store.tokens.first())
        assertEquals(saved.user.id, store.getUserId())

        store.clearSession()
        assertNull(store.user.first())
        assertNull(store.tokens.first())
        val stored = preferences.data.first().asMap().mapKeys { it.key.name }
        assertEquals(mapOf("user_id" to saved.user.id.toString()), stored)
    }

    @Test
    fun oldRequestCannotUseANewLoginForTheSameUser() = runBlocking {
        val alice = session("alice")
        val newTokens = SessionTokens(alice.tokens.accessToken, alice.tokens.refreshToken)
        store.saveSession(alice.user, newTokens)
        val authenticator = authenticator { error("A previous login must not refresh this session") }

        assertNull(authenticator.authenticate(null, unauthorized(alice)))
        assertFalse(store.clearSession(alice.tokens))
        assertEquals(newTokens, store.tokens.first())
    }

    @Test
    fun keepsOfflineDataForTheSameOwnerAndClearsItBeforePublishingADifferentAccount() = runBlocking {
        val account = AccountSession(store)
        val alice = session("alice")
        val bob = session("bob")
        store.saveSession(alice.user, alice.tokens)
        store.clearSession()

        account.start(alice.user, alice.tokens) { error("The owner has not changed") }
        assertEquals(alice.user.id, account.activeAccountId.first())

        val failure = IOException("Could not clear offline data")
        val failedSwitch = runCatching { account.start(bob.user, bob.tokens) { throw failure } }
        assertEquals(failure, failedSwitch.exceptionOrNull())
        assertEquals(alice.user, store.user.first())
        assertEquals(alice.tokens, store.tokens.first())
        assertEquals(alice.user.id, store.getUserId())

        account.start(bob.user, bob.tokens) { previousId ->
            assertEquals(alice.user.id, previousId)
            assertEquals(alice.user.id, account.activeAccountId.first())
        }
        assertEquals(bob.user, store.user.first())
        assertEquals(bob.tokens, store.tokens.first())
        assertEquals(bob.user.id, store.getUserId())
    }

    @Test
    fun refusesToStartWhenTheOfflineOwnerCannotBeRead() = runBlocking {
        val alice = session("alice")
        check(file.mkdir())
        val result = runCatching {
            AccountSession(store).start(alice.user, alice.tokens) { error("Unexpected cleanup") }
        }

        assertTrue(result.exceptionOrNull() is IOException)
    }

    @Test
    fun refreshResultCannotRestoreASessionAfterLogout() = runBlocking {
        val alice = session("alice")
        store.saveSession(alice.user, alice.tokens)
        val authenticator = authenticator {
            store.clearSession()
            AuthResponse("new-access", "new-refresh", userResponse(alice))
        }

        assertNull(authenticator.authenticate(null, unauthorized(alice)))
        assertNull(store.user.first())
        assertNull(store.tokens.first())
        assertEquals(alice.user.id, store.getUserId())
    }

    @Test
    fun refresh401CannotClearANewerAccount() = runBlocking {
        val alice = session("alice")
        val bob = session("bob")
        store.saveSession(alice.user, alice.tokens)
        val authenticator = authenticator {
            store.saveSession(bob.user, bob.tokens)
            throw unauthorizedRefresh()
        }

        assertNull(authenticator.authenticate(null, unauthorized(alice)))
        assertEquals(bob.user, store.user.first())
        assertEquals(bob.tokens, store.tokens.first())
    }

    @Test
    fun refusesToRetryAnOldRequestUsingAnotherAccountsToken() = runBlocking {
        val alice = session("alice")
        val bob = session("bob")
        store.saveSession(bob.user, bob.tokens)
        val authenticator = authenticator { error("A different account must not refresh this request") }

        assertNull(authenticator.authenticate(null, unauthorized(alice)))
    }

    @Test
    fun refresh401ClearsTheCurrentProfileAndKeepsTheOfflineOwner() = runBlocking {
        val alice = session("alice")
        store.saveSession(alice.user, alice.tokens)
        val authenticator = authenticator { throw unauthorizedRefresh() }

        assertNull(authenticator.authenticate(null, unauthorized(alice)))
        assertNull(store.user.first())
        assertNull(store.tokens.first())
        assertEquals(alice.user.id, store.getUserId())
        assertNull(preferences.data.first()[stringPreferencesKey("email")])
    }

    @Test
    fun refreshRetriesWithNewTokensAndKeepsTheProfile() = runBlocking {
        val alice = session("alice")
        val replacement = alice.tokens.copy(accessToken = "new-access", refreshToken = "new-refresh")
        store.saveSession(alice.user, alice.tokens)
        val authenticator = authenticator { request ->
            assertEquals(alice.tokens.refreshToken, request.refreshToken)
            AuthResponse(replacement.accessToken, replacement.refreshToken, userResponse(alice))
        }

        val retry = authenticator.authenticate(null, unauthorized(alice))
        assertEquals("Bearer new-access", retry?.header("Authorization"))
        assertEquals(alice.user, store.user.first())
        assertEquals(replacement, store.tokens.first())
    }

    @Test
    fun profileAndTokenChangesOnlyEmitOnTheirOwnFlow() = runBlocking {
        val (user, tokens) = session("alice")
        store.saveSession(user, tokens)
        val initial = preferences.data.first()
        val updated = user.copy(avatarUrl = null)
        store.updateUser(updated)
        val profileChange = preferences.data.first()
        val refreshed = tokens.copy(accessToken = "new-access", refreshToken = "new-refresh")
        assertTrue(store.updateTokens(tokens, refreshed))
        val tokenChange = preferences.data.first()

        // Replay each persisted snapshot so a slow collector cannot skip an intermediate edit.
        val snapshots = object : DataStore<Preferences> by preferences {
            override val data = flowOf(initial, profileChange, tokenChange)
        }
        val reader = SessionDataStore(snapshots)
        assertEquals(listOf(user, updated), reader.user.toList())
        assertEquals(listOf(tokens, refreshed), reader.tokens.toList())
        assertFalse(store.clearSession(tokens))
        assertFalse(store.updateTokens(tokens, tokens))
        assertEquals(refreshed, store.tokens.first())
    }

    @Test
    fun missingProfileInvalidatesBothFlowsAndMalformedOwnerBlocksLogin() = runBlocking {
        val (user, tokens) = session("alice")
        store.saveSession(user, tokens)
        preferences.edit { it.remove(stringPreferencesKey("email")) }
        assertNull(store.user.first())
        assertNull(store.tokens.first())
        assertEquals(user.id, store.getUserId())

        preferences.edit { it[stringPreferencesKey("user_id")] = "invalid" }
        val result = runCatching { AccountSession(store).start(user, tokens) { error("Unexpected cleanup") } }
        assertTrue(result.exceptionOrNull() is IOException)
    }

    private fun authenticator(onRefresh: suspend (RefreshTokenRequest) -> AuthResponse): TokenAuthenticator {
        val api = object : AuthApi {
            override suspend fun register(request: RegisterRequest): AuthResponse = error("Unexpected registration")

            override suspend fun login(request: LoginRequest): AuthResponse = error("Unexpected login")

            override suspend fun refresh(request: RefreshTokenRequest): AuthResponse = onRefresh(request)

            override suspend fun logout(request: RefreshTokenRequest) = error("Unexpected logout")
        }
        return TokenAuthenticator(store, api)
    }

    private fun unauthorized(session: TestAccount): Response = Response.Builder()
        .request(Request.Builder().url("https://example.test/library").build().withSessionTokens(session.tokens))
        .protocol(Protocol.HTTP_1_1)
        .code(401)
        .message("Unauthorized")
        .build()

    private fun unauthorizedRefresh() = HttpException(retrofit2.Response.error<AuthResponse>(401, "".toResponseBody()))

    private data class TestAccount(val user: User, val tokens: SessionTokens)

    private fun session(name: String): TestAccount {
        val user = User(Uuid.random(), name, "$name@example.test", UserRole.ADMIN, "https://example.test/avatar/$name")
        return TestAccount(user, SessionTokens("$name-access", "$name-refresh"))
    }

    private fun userResponse(session: TestAccount) = UserResponse(
        id = session.user.id,
        username = session.user.username,
        email = session.user.email,
        role = session.user.role,
        avatarUrl = session.user.avatarUrl
    )
}
