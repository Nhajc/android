package com.nhajc.android.data.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nhajc.android.data.model.DownloadSort
import com.nhajc.android.data.model.LibrarySettings
import com.nhajc.android.data.model.LibrarySort
import com.nhajc.android.data.model.LibraryTab
import com.nhajc.android.data.model.LibraryView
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

class LibraryDataStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val preferences by lazy {
        PreferenceDataStoreFactory.create(scope = scope) { folder.root.resolve("library.preferences_pb") }
    }
    private val store by lazy { LibraryDataStore(preferences) }

    @After
    fun closeStore() {
        scope.cancel()
    }

    @Test
    fun restoresTheViewOfEachTabIndependentlyOfDownloads() = runBlocking {
        assertEquals(LibrarySettings(), store.librarySettings.first())
        store.setLibraryView(LibraryTab.RELEASES, LibraryView.COVERS)
        store.setDownloadView(LibraryView.GRID)
        store.setDownloadSort(DownloadSort.NAME)
        store.setReleaseSort(LibrarySort.ARTIST)

        store.setLibraryTab(LibraryTab.PLAYLISTS)
        assertEquals(LibraryView.LIST, store.librarySettings.first().view)
        store.setLibraryView(LibraryTab.PLAYLISTS, LibraryView.GRID)
        assertEquals(LibraryView.GRID, store.librarySettings.first().view)

        store.setLibraryTab(LibraryTab.RELEASES)
        val library = store.librarySettings.first()
        assertEquals(LibraryView.COVERS, library.view)
        assertEquals(LibrarySort.ARTIST, library.releaseSort)
        assertEquals(LibraryView.GRID, store.downloadView.first())
        assertEquals(DownloadSort.NAME, store.downloadSort.first())
    }

    @Test
    fun fallsBackToDefaultsForUnknownNames() = runBlocking {
        preferences.edit {
            it[stringPreferencesKey("library_tab")] = "unknown"
            it[stringPreferencesKey("library_view_releases")] = "unknown"
            it[stringPreferencesKey("download_view")] = "unknown"
            it[stringPreferencesKey("download_sort")] = "unknown"
        }
        assertEquals(LibrarySettings(), store.librarySettings.first())
        assertEquals(LibraryView.LIST, store.downloadView.first())
        assertEquals(DownloadSort.RECENT, store.downloadSort.first())
    }
}
