package com.nhajc.android.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.nhajc.android.data.datastore.LibraryDataStore
import com.nhajc.android.data.datastore.MusicMapDataStore
import com.nhajc.android.data.datastore.QueueDataStore
import com.nhajc.android.data.datastore.SessionDataStore
import com.nhajc.android.data.datastore.SettingsDataStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

private val Context.sessionDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "session")

private val Context.settingsDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "settings")

private val Context.libraryDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "library")

private val Context.queueDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "queue")

private val Context.musicMapDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "music_map")

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {
    @Provides
    @Singleton
    fun sessionDataStore(@ApplicationContext context: Context): SessionDataStore =
        SessionDataStore(context.sessionDataStore)

    @Provides
    @Singleton
    fun settingsDataStore(@ApplicationContext context: Context): SettingsDataStore =
        SettingsDataStore(context.settingsDataStore)

    @Provides
    @Singleton
    fun libraryDataStore(@ApplicationContext context: Context): LibraryDataStore =
        LibraryDataStore(context.libraryDataStore)

    @Provides
    @Singleton
    fun queueDataStore(@ApplicationContext context: Context): QueueDataStore = QueueDataStore(context.queueDataStore)

    @Provides
    @Singleton
    fun musicMapDataStore(@ApplicationContext context: Context): MusicMapDataStore =
        MusicMapDataStore(context.musicMapDataStore)
}
