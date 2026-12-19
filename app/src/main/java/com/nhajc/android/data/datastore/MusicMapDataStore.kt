package com.nhajc.android.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nhajc.android.data.model.MusicMapSettings
import java.io.IOException
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class MusicMapDataStore(private val dataStore: DataStore<Preferences>) {
    private val ownerIdKey = stringPreferencesKey("owner_id")
    private val enabledKey = booleanPreferencesKey("enabled")
    private val epochKey = stringPreferencesKey("epoch")
    private val confirmationIdKey = stringPreferencesKey("confirmation_id")
    private val regionCodeKey = stringPreferencesKey("region_code")
    private val confirmedAtKey = stringPreferencesKey("confirmed_at")
    private val expiresAtKey = stringPreferencesKey("expires_at")

    private val preferences = dataStore.data.catch {
        if (it !is IOException) throw it
        emit(emptyPreferences())
    }

    fun observeSettings(owner: Uuid): Flow<MusicMapSettings?> = preferences.map { values ->
        if (values[ownerIdKey] != owner.toString()) return@map null

        MusicMapSettings(
            enabled = values[enabledKey] ?: false,
            epoch = values[epochKey]?.let(Uuid::parse),
            confirmationId = values[confirmationIdKey]?.let(Uuid::parse),
            regionCode = values[regionCodeKey],
            confirmedAt = values[confirmedAtKey]?.let(Instant::parse),
            expiresAt = values[expiresAtKey]?.let(Instant::parse)
        )
    }.distinctUntilChanged()

    suspend fun getSettings(owner: Uuid): MusicMapSettings? = observeSettings(owner).first()

    suspend fun saveSettings(owner: Uuid, settings: MusicMapSettings) {
        dataStore.edit { values ->
            values.clear()
            values[ownerIdKey] = owner.toString()
            values[enabledKey] = settings.enabled
            settings.epoch?.let { values[epochKey] = it.toString() }
            settings.confirmationId?.let { values[confirmationIdKey] = it.toString() }
            settings.regionCode?.let { values[regionCodeKey] = it }
            settings.confirmedAt?.let { values[confirmedAtKey] = it.toString() }
            settings.expiresAt?.let { values[expiresAtKey] = it.toString() }
        }
    }

    suspend fun clear(owner: Uuid) {
        dataStore.edit { values ->
            if (values[ownerIdKey] == owner.toString()) values.clear()
        }
    }
}
