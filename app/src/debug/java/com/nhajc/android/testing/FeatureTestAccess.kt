package com.nhajc.android.testing

import com.nhajc.android.data.database.AppDatabase
import com.nhajc.android.data.datastore.SessionDataStore
import com.nhajc.android.data.network.AuthApi
import com.nhajc.android.data.network.PlaylistApi
import com.nhajc.android.data.repository.CommentRepository
import com.nhajc.android.data.repository.DownloadRepository
import com.nhajc.android.data.repository.PlaylistRepository
import com.nhajc.android.data.repository.ReleaseRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Available only in debug builds; instrumented integration tests use the real app graph. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface FeatureTestAccess {
    fun session(): SessionDataStore

    fun auth(): AuthApi

    fun playlists(): PlaylistRepository

    fun playlistApi(): PlaylistApi

    fun releases(): ReleaseRepository

    fun comments(): CommentRepository

    fun downloads(): DownloadRepository

    fun database(): AppDatabase
}
