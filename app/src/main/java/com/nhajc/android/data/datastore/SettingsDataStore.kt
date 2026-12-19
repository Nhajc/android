package com.nhajc.android.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nhajc.android.data.model.AudioQuality
import com.nhajc.android.data.model.ThemeMode
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class SettingsDataStore(private val dataStore: DataStore<Preferences>) {
    private val audioQualityKey = stringPreferencesKey("audio_quality")
    private val downloadQualityKey = stringPreferencesKey("download_quality")
    private val themeModeKey = stringPreferencesKey("theme_mode")

    private val preferences = dataStore.data.catch {
        if (it !is IOException) throw it
        emit(emptyPreferences())
    }

    val audioQuality: Flow<AudioQuality> = preferences.map { values ->
        AudioQuality.entries.find { it.name == values[audioQualityKey] } ?: AudioQuality.LOSSLESS
    }.distinctUntilChanged()

    val downloadQuality: Flow<AudioQuality> = preferences.map { values ->
        AudioQuality.entries.find { it.name == values[downloadQualityKey] } ?: AudioQuality.LOSSLESS
    }.distinctUntilChanged()

    val themeMode: Flow<ThemeMode> = preferences.map { values ->
        ThemeMode.entries.find { it.name == values[themeModeKey] } ?: ThemeMode.SYSTEM
    }.distinctUntilChanged()

    suspend fun setAudioQuality(quality: AudioQuality) {
        dataStore.edit { values ->
            values[audioQualityKey] = quality.name
        }
    }

    suspend fun setDownloadQuality(quality: AudioQuality) {
        dataStore.edit { values ->
            values[downloadQualityKey] = quality.name
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { values ->
            values[themeModeKey] = mode.name
        }
    }
}
