package com.nhajc.android.data.repository

import com.nhajc.android.data.datastore.SessionDataStore
import com.nhajc.android.data.model.AppError
import com.nhajc.android.data.model.AppException
import com.nhajc.android.data.model.SessionTokens
import com.nhajc.android.data.model.User
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class AccountSession @Inject constructor(private val dataStore: SessionDataStore) {
    val accountMutex = Mutex()
    val activeAccountId = dataStore.user.map { it?.id }.distinctUntilChanged()

    suspend fun <T> withAccount(block: suspend (Uuid) -> T): T = accountMutex.withLock {
        val accountId = activeAccountId.first() ?: throw AppException(AppError.SESSION_ENDED)
        block(accountId)
    }

    suspend fun start(user: User, tokens: SessionTokens, clearPreviousAccount: suspend (Uuid) -> Unit) =
        accountMutex.withLock {
            val previousId = dataStore.getUserId()
            if (previousId != null && previousId != user.id) {
                clearPreviousAccount(previousId)
            }
            dataStore.saveSession(user, tokens)
        }
}
