package com.nhajc.android.data.model

enum class LibrarySort { RECENT, NAME, ARTIST, DOWNLOADED }

enum class LibraryTab(val sortOptions: List<LibrarySort> = LibrarySort.entries) {
    RELEASES,
    PLAYLISTS,
    FAVORITES,
    DOWNLOADS(listOf(LibrarySort.RECENT, LibrarySort.NAME, LibrarySort.ARTIST)),
    ARTISTS(listOf(LibrarySort.RECENT, LibrarySort.NAME))
}

enum class LibraryView { LIST, GRID, COVERS }

data class LibrarySettings(
    val tab: LibraryTab = LibraryTab.RELEASES,
    val view: LibraryView = LibraryView.LIST,
    val sort: LibrarySort = LibrarySort.RECENT
)

enum class LibraryError {
    INVALID_INPUT,
    SESSION_ENDED,
    NETWORK,
    INVALID_RESPONSE,
    SERVER
}

class LibraryException(val error: LibraryError, cause: Throwable? = null) : Exception(error.name, cause)
