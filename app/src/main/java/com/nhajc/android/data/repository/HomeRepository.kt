package com.nhajc.android.data.repository

import com.nhajc.android.data.database.AppDatabase
import com.nhajc.android.data.database.model.asModel
import com.nhajc.android.data.model.HomeContent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

@Singleton
class HomeRepository @Inject constructor(database: AppDatabase, private val libraryRepository: LibraryRepository) {
    // Read the local library so cached content remains visible without a connection.
    val content: Flow<HomeContent> = combine(
        database.releaseDao().homeReleases(8),
        database.playlistDao().homePlaylists(8),
        database.artistDao().homeArtists(8),
        database.songDao().homeFavorites(6)
    ) { releases, playlists, artists, favorites ->
        HomeContent(
            releases = releases.map { it.asModel() },
            playlists = playlists.map { it.asModel() },
            artists = artists.map { it.asModel() },
            favorites = favorites.map { it.asModel() }
        )
    }

    suspend fun refresh() = libraryRepository.sync()
}
