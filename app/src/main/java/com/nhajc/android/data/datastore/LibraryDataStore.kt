package com.nhajc.android.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nhajc.android.data.model.ArtistSort
import com.nhajc.android.data.model.DownloadSort
import com.nhajc.android.data.model.LibrarySettings
import com.nhajc.android.data.model.LibrarySort
import com.nhajc.android.data.model.LibraryTab
import com.nhajc.android.data.model.LibraryView
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class LibraryDataStore(private val dataStore: DataStore<Preferences>) {
    private val defaults = LibrarySettings()
    private val libraryTabKey = stringPreferencesKey("library_tab")
    private val libraryViewKeys = LibraryTab.entries.associateWith {
        stringPreferencesKey("library_view_${it.name.lowercase()}")
    }
    private val downloadViewKey = stringPreferencesKey("download_view")
    private val releaseSortKey = stringPreferencesKey("release_sort")
    private val playlistSortKey = stringPreferencesKey("playlist_sort")
    private val artistSortKey = stringPreferencesKey("artist_sort")
    private val favoriteSortKey = stringPreferencesKey("favorite_sort")
    private val downloadSortKey = stringPreferencesKey("download_sort")

    private val preferences = dataStore.data.catch {
        if (it !is IOException) throw it
        emit(emptyPreferences())
    }

    val librarySettings: Flow<LibrarySettings> = preferences.map { values ->
        val tab = LibraryTab.entries.find { it.name == values[libraryTabKey] } ?: defaults.tab
        val viewKey = libraryViewKeys.getValue(tab)

        LibrarySettings(
            tab = tab,
            view = LibraryView.entries.find { it.name == values[viewKey] } ?: defaults.view,
            releaseSort = LibrarySort.entries.find { it.name == values[releaseSortKey] } ?: defaults.releaseSort,
            playlistSort = LibrarySort.entries.find { it.name == values[playlistSortKey] } ?: defaults.playlistSort,
            artistSort = ArtistSort.entries.find { it.name == values[artistSortKey] } ?: defaults.artistSort,
            favoriteSort = LibrarySort.entries.find { it.name == values[favoriteSortKey] } ?: defaults.favoriteSort
        )
    }.distinctUntilChanged()

    val downloadSort: Flow<DownloadSort> = preferences.map { values ->
        DownloadSort.entries.find { it.name == values[downloadSortKey] } ?: DownloadSort.RECENT
    }.distinctUntilChanged()

    val downloadView: Flow<LibraryView> = preferences.map { values ->
        LibraryView.entries.find { it.name == values[downloadViewKey] } ?: LibraryView.LIST
    }.distinctUntilChanged()

    suspend fun setLibraryTab(tab: LibraryTab) = save(libraryTabKey, tab)

    suspend fun setLibraryView(tab: LibraryTab, view: LibraryView) = save(libraryViewKeys.getValue(tab), view)

    suspend fun setDownloadView(view: LibraryView) = save(downloadViewKey, view)

    suspend fun setReleaseSort(sort: LibrarySort) = save(releaseSortKey, sort)

    suspend fun setPlaylistSort(sort: LibrarySort) = save(playlistSortKey, sort)

    suspend fun setArtistSort(sort: ArtistSort) = save(artistSortKey, sort)

    suspend fun setFavoriteSort(sort: LibrarySort) = save(favoriteSortKey, sort)

    suspend fun setDownloadSort(sort: DownloadSort) = save(downloadSortKey, sort)

    private suspend fun save(key: Preferences.Key<String>, value: Enum<*>) {
        dataStore.edit { values ->
            values[key] = value.name
        }
    }
}
