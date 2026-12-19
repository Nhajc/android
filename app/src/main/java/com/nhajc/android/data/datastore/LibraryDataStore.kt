package com.nhajc.android.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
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
    private val libraryTabKey = stringPreferencesKey("library_tab")
    private val libraryViewKeys = mapOf(
        LibraryTab.RELEASES to stringPreferencesKey("release_view"),
        LibraryTab.PLAYLISTS to stringPreferencesKey("playlist_view"),
        LibraryTab.ARTISTS to stringPreferencesKey("artist_view"),
        LibraryTab.FAVORITES to stringPreferencesKey("favorite_view"),
        LibraryTab.DOWNLOADS to stringPreferencesKey("download_view")
    )
    private val librarySortKeys = mapOf(
        LibraryTab.RELEASES to stringPreferencesKey("release_sort"),
        LibraryTab.PLAYLISTS to stringPreferencesKey("playlist_sort"),
        LibraryTab.ARTISTS to stringPreferencesKey("artist_sort"),
        LibraryTab.FAVORITES to stringPreferencesKey("favorite_sort"),
        LibraryTab.DOWNLOADS to stringPreferencesKey("download_sort")
    )

    private val preferences = dataStore.data.catch {
        if (it !is IOException) throw it
        emit(emptyPreferences())
    }

    val librarySettings: Flow<LibrarySettings> = preferences.map { values ->
        val tab = LibraryTab.entries.find { it.name == values[libraryTabKey] } ?: LibraryTab.RELEASES
        val view = values[libraryViewKeys.getValue(tab)]
        val sort = values[librarySortKeys.getValue(tab)]

        LibrarySettings(
            tab = tab,
            view = LibraryView.entries.find { it.name == view } ?: LibraryView.LIST,
            sort = tab.sortOptions.find { it.name == sort } ?: LibrarySort.RECENT
        )
    }.distinctUntilChanged()

    suspend fun setLibraryTab(tab: LibraryTab) = save(libraryTabKey, tab)

    suspend fun setLibraryView(tab: LibraryTab, view: LibraryView) = save(libraryViewKeys.getValue(tab), view)

    suspend fun setLibrarySort(tab: LibraryTab, sort: LibrarySort) {
        require(sort in tab.sortOptions)
        save(librarySortKeys.getValue(tab), sort)
    }

    private suspend fun save(key: Preferences.Key<String>, value: Enum<*>) {
        dataStore.edit { values ->
            values[key] = value.name
        }
    }
}
