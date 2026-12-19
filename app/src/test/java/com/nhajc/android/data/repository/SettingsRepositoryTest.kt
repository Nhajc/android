package com.nhajc.android.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nhajc.android.data.datastore.SettingsDataStore
import com.nhajc.android.data.model.AudioQuality
import com.nhajc.android.data.model.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val dataStore by lazy {
        PreferenceDataStoreFactory.create(scope = scope) { folder.root.resolve("settings.preferences_pb") }
    }
    private val settings by lazy { SettingsRepository(SettingsDataStore(dataStore)) }

    @After
    fun closeStore() {
        scope.cancel()
    }

    @Test
    fun preservesDefaultsAndPersistsTheme() = runBlocking {
        assertEquals(AudioQuality.LOSSLESS, settings.audioQuality.first())
        assertEquals(AudioQuality.LOSSLESS, settings.downloadQuality.first())
        assertEquals(ThemeMode.SYSTEM, settings.themeMode.first())

        settings.setAudioQuality(AudioQuality.MEDIUM)
        settings.setDownloadQuality(AudioQuality.HIGH)
        settings.setThemeMode(ThemeMode.DARK)
        assertEquals(AudioQuality.MEDIUM, settings.audioQuality.first())
        assertEquals(AudioQuality.HIGH, settings.downloadQuality.first())
        assertEquals(ThemeMode.DARK, settings.themeMode.first())
    }

    @Test
    fun unknownValuesUseDefaults() = runBlocking {
        dataStore.edit {
            it[stringPreferencesKey("audio_quality")] = "unknown"
            it[stringPreferencesKey("download_quality")] = "unknown"
            it[stringPreferencesKey("theme_mode")] = "unknown"
        }
        assertEquals(AudioQuality.LOSSLESS, settings.audioQuality.first())
        assertEquals(AudioQuality.LOSSLESS, settings.downloadQuality.first())
        assertEquals(ThemeMode.SYSTEM, settings.themeMode.first())
    }
}
