package com.nhajc.android.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import com.nhajc.android.data.model.QueueState
import java.io.IOException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first

class QueueDataStore(private val dataStore: DataStore<Preferences>) {
    private val hasStartedKey = booleanPreferencesKey("started")
    private val positionKey = intPreferencesKey("position")
    private val songElapsedMsKey = longPreferencesKey("song_elapsed_ms")

    private val preferences = dataStore.data.catch {
        if (it !is IOException) throw it
        emit(emptyPreferences())
    }

    suspend fun getState(): QueueState {
        val values = preferences.first()

        return QueueState(
            position = values[positionKey] ?: 0,
            songElapsedMs = values[songElapsedMsKey] ?: 0L,
            hasStarted = values[hasStartedKey] ?: false
        )
    }

    suspend fun setState(state: QueueState) {
        dataStore.edit { values ->
            values[positionKey] = state.position
            values[songElapsedMsKey] = state.songElapsedMs
            if (state.hasStarted) values[hasStartedKey] = true else values.remove(hasStartedKey)
        }
    }
}
