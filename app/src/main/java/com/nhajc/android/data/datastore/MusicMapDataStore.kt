package com.nhajc.android.data.datastore

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nhajc.android.data.network.model.MusicListenRequest
import com.nhajc.android.data.network.model.MusicPreferencesResponse
import com.nhajc.android.data.network.networkJson
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

private val Context.musicMapDataStore by preferencesDataStore(name = "music_map")

/** Small account-scoped settings and a durable hand-off to the Room outbox. */
@Singleton
class MusicMapDataStore @Inject constructor(@ApplicationContext context: Context) {
    private val store = context.musicMapDataStore

    private fun preferencesKey(owner: String) = stringPreferencesKey("preferences_$owner")

    private fun pendingKey(owner: String) = stringPreferencesKey("pending_start_$owner")

    fun observePreferences(owner: String) = store.data.map { values ->
        values[preferencesKey(owner)]?.let { networkJson.decodeFromString<MusicPreferencesResponse>(it) }
    }

    suspend fun preferences(owner: String) = observePreferences(owner).first()

    suspend fun savePreferences(owner: String, response: MusicPreferencesResponse, reset: Boolean) {
        store.edit { values ->
            values[preferencesKey(owner)] = networkJson.encodeToString(response)
            if (reset) values.remove(pendingKey(owner))
        }
    }

    // Called before the legacy Room tables are dropped. Retrying a migration is harmless.
    internal suspend fun importPreferences(owner: String, payload: String) {
        val response = networkJson.decodeFromString<MusicPreferencesResponse>(payload)
        store.edit { values ->
            if (values[preferencesKey(owner)] == null) {
                values[preferencesKey(owner)] = networkJson.encodeToString(response)
            }
        }
    }

    suspend fun pendingStart(owner: String): MusicListenRequest? = store.data.first()[pendingKey(owner)]?.let {
        networkJson.decodeFromString<MusicListenRequest>(it)
    }

    suspend fun savePendingStart(owner: String, event: MusicListenRequest) {
        store.edit { it[pendingKey(owner)] = networkJson.encodeToString(event) }
    }

    suspend fun clearPendingStart(owner: String) {
        store.edit { it.remove(pendingKey(owner)) }
    }

    suspend fun clear(owner: String) {
        store.edit {
            it.remove(preferencesKey(owner))
            it.remove(pendingKey(owner))
        }
    }
}
