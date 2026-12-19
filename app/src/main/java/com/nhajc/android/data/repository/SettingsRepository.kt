package com.nhajc.android.data.repository

import com.nhajc.android.data.datastore.SettingsDataStore
import com.nhajc.android.data.model.AudioQuality
import com.nhajc.android.data.model.ThemeMode
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepository @Inject constructor(private val dataStore: SettingsDataStore) {
    val audioQuality = dataStore.audioQuality
    val downloadQuality = dataStore.downloadQuality
    val themeMode = dataStore.themeMode

    suspend fun setAudioQuality(quality: AudioQuality) = dataStore.setAudioQuality(quality)

    suspend fun setDownloadQuality(quality: AudioQuality) = dataStore.setDownloadQuality(quality)

    suspend fun setThemeMode(mode: ThemeMode) = dataStore.setThemeMode(mode)
}
