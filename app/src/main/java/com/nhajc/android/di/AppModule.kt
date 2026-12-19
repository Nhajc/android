package com.nhajc.android.di

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.nhajc.android.data.database.AppDatabase
import com.nhajc.android.data.database.ArtistDao
import com.nhajc.android.data.database.LibraryMigration
import com.nhajc.android.data.database.LibraryQueryMigration
import com.nhajc.android.data.database.MusicMapCleanupMigration
import com.nhajc.android.data.database.MusicMapDao
import com.nhajc.android.data.database.MusicMapMigration
import com.nhajc.android.data.datastore.MusicMapDataStore
import com.nhajc.android.data.datastore.SessionDataStore
import com.nhajc.android.data.datastore.sessionDataStore
import com.nhajc.android.data.network.SearchApi
import com.nhajc.android.data.repository.ApiSearchRepository
import com.nhajc.android.data.repository.SearchRepository
import com.nhajc.android.data.repository.SettingsRepository
import com.nhajc.android.data.repository.settingsDataStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun searchRepository(api: SearchApi): SearchRepository = ApiSearchRepository(api)

    @Provides
    @Singleton
    fun sessionDataStore(@ApplicationContext context: Context): SessionDataStore =
        SessionDataStore(context.sessionDataStore)

    @Provides
    @Singleton
    fun settingsRepository(@ApplicationContext context: Context): SettingsRepository =
        SettingsRepository(context.settingsDataStore)

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context, musicMapStore: MusicMapDataStore): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "nhajc.db")
            .setDriver(BundledSQLiteDriver())
            .addMigrations(
                LibraryMigration,
                MusicMapMigration,
                MusicMapCleanupMigration(musicMapStore),
                LibraryQueryMigration
            )
            .build()

    @Provides
    @Singleton
    fun artistDao(database: AppDatabase): ArtistDao = database.artistDao()

    @Provides
    @Singleton
    fun musicMapDao(database: AppDatabase): MusicMapDao = database.musicMapDao()
}
