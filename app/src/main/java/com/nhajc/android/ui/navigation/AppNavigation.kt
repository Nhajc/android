package com.nhajc.android.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.nhajc.android.R
import com.nhajc.android.ui.admin.AdminScreen
import com.nhajc.android.ui.admin.artist.AdminArtistScreen
import com.nhajc.android.ui.admin.artistform.AdminArtistFormScreen
import com.nhajc.android.ui.admin.artists.AdminArtistsScreen
import com.nhajc.android.ui.admin.genreform.AdminGenreFormScreen
import com.nhajc.android.ui.admin.genres.AdminGenresScreen
import com.nhajc.android.ui.admin.release.AdminReleaseScreen
import com.nhajc.android.ui.admin.releaseform.AdminReleaseFormScreen
import com.nhajc.android.ui.admin.releases.AdminReleasesScreen
import com.nhajc.android.ui.admin.upload.AdminUploadScreen
import com.nhajc.android.ui.artist.ArtistScreen
import com.nhajc.android.ui.auth.login.LoginScreen
import com.nhajc.android.ui.auth.register.RegisterScreen
import com.nhajc.android.ui.home.HomeScreen
import com.nhajc.android.ui.library.LibraryScreen
import com.nhajc.android.ui.musicmap.MusicMapScreen
import com.nhajc.android.ui.player.player.MiniPlayer
import com.nhajc.android.ui.player.player.PlayerScreen
import com.nhajc.android.ui.playlist.playlist.PlaylistScreen
import com.nhajc.android.ui.release.ReleaseScreen
import com.nhajc.android.ui.search.SearchScreen
import com.nhajc.android.ui.settings.SettingsScreen
import kotlin.uuid.Uuid
import kotlinx.serialization.Serializable

@Serializable
data object LoginNavKey : NavKey

@Serializable
data object RegisterNavKey : NavKey

@Serializable
data object HomeNavKey : NavKey

@Serializable
data class MusicMapNavKey(val region: String = "VN") : NavKey

@Serializable
data object SearchNavKey : NavKey

@Serializable
data object LibraryNavKey : NavKey

@Serializable
data object SettingsNavKey : NavKey

/** Admin destinations hide the mini player and leave the back stack when admin access ends. */
sealed interface AdminKey : NavKey

@Serializable
data object AdminNavKey : AdminKey

@Serializable
data object AdminArtistsNavKey : AdminKey

@Serializable
data class AdminArtistNavKey(val id: Uuid, val saved: Boolean = false) : AdminKey

@Serializable
data class AdminArtistFormNavKey(val id: Uuid? = null, val name: String = "", val imageUrl: String? = null) :
    AdminKey

@Serializable
data class AdminGenresNavKey(val saved: Boolean = false) : AdminKey

@Serializable
data class AdminGenreFormNavKey(val id: Uuid? = null, val name: String = "") : AdminKey

@Serializable
data object AdminReleasesNavKey : AdminKey

@Serializable
data class AdminReleaseNavKey(val id: Uuid, val saved: Boolean = false) : AdminKey

@Serializable
data class AdminReleaseFormNavKey(val id: Uuid? = null) : AdminKey

@Serializable
data class AdminUploadNavKey(val releaseId: Uuid) : AdminKey

@Serializable
data object PlayerNavKey : NavKey

@Serializable
data class ArtistNavKey(val id: Uuid) : NavKey

@Serializable
data class ReleaseNavKey(val id: Uuid) : NavKey

@Serializable
data class PlaylistNavKey(val id: Uuid) : NavKey

private enum class TopLevelDestination(
    val navKey: NavKey,
    @StringRes val label: Int,
    val icon: ImageVector,
    val selectedIcon: ImageVector
) {
    HOME(HomeNavKey, R.string.home, Icons.Outlined.Home, Icons.Filled.Home),
    SEARCH(SearchNavKey, R.string.search, Icons.Outlined.Search, Icons.Filled.Search),
    LIBRARY(
        LibraryNavKey,
        R.string.library,
        Icons.Outlined.LibraryMusic,
        Icons.Filled.LibraryMusic
    ),
    ADMIN(
        AdminNavKey,
        R.string.admin_title_home,
        Icons.Outlined.AdminPanelSettings,
        Icons.Filled.AdminPanelSettings
    )
}

@Composable
fun AuthNavigation() {
    val backStack = rememberNavBackStack(LoginNavKey)

    AppNavDisplay(
        backStack = backStack,
        entryProvider = entryProvider {
            entry<LoginNavKey> {
                LoginScreen(onRegister = { backStack.add(RegisterNavKey) })
            }

            entry<RegisterNavKey> {
                RegisterScreen(onLogin = { backStack.removeLastOrNull() })
            }
        }
    )
}

@Composable
fun MainNavigation(viewModel: MainNavigationViewModel = hiltViewModel()) {
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    MainNavigationContent(isAdmin)
}

@Composable
private fun MainNavigationContent(isAdmin: Boolean) {
    val backStack = rememberNavBackStack(HomeNavKey)
    var adminBusy by remember { mutableStateOf(false) }
    val destinations = TopLevelDestination.entries.filter { destination ->
        destination != TopLevelDestination.ADMIN || isAdmin
    }
    LaunchedEffect(isAdmin) {
        if (!isAdmin) {
            backStack.removeAll { it is AdminKey }
            adminBusy = false
        }
    }

    val currentDestination =
        destinations.lastOrNull { it.navKey in backStack } ?: TopLevelDestination.HOME
    val isPlayerOpen = backStack.last() == PlayerNavKey
    val isAdminOpen = backStack.last() is AdminKey

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        bottomBar = {
            if (!isPlayerOpen) {
                Column {
                    if (!isAdminOpen) {
                        MiniPlayer(onOpen = { backStack.add(PlayerNavKey) })
                    }

                    NavigationBar {
                        destinations.forEach { destination ->
                            val selected = destination == currentDestination

                            val icon = if (selected) {
                                destination.selectedIcon
                            } else {
                                destination.icon
                            }

                            NavigationBarItem(
                                selected = selected,
                                enabled = !adminBusy,
                                onClick = {
                                    if (adminBusy || backStack.lastOrNull() == destination.navKey) {
                                        return@NavigationBarItem
                                    }
                                    backStack.retainAll { it == HomeNavKey }

                                    if (destination != TopLevelDestination.HOME) {
                                        backStack.add(destination.navKey)
                                    }
                                },
                                icon = {
                                    Icon(icon, contentDescription = null)
                                },
                                label = { Text(stringResource(destination.label)) }
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        AppNavDisplay(
            backStack = backStack,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
            entryProvider = entryProvider {
                entry<HomeNavKey> {
                    HomeScreen(
                        onOpenSettings = { backStack.add(SettingsNavKey) },
                        onOpenSearch = { backStack.add(SearchNavKey) },
                        onOpenLibrary = { backStack.add(LibraryNavKey) },
                        onOpenMusicMap = { backStack.add(MusicMapNavKey()) },
                        onOpenMusicRegion = { backStack.add(MusicMapNavKey(it)) },
                        onOpenArtist = { id -> backStack.add(ArtistNavKey(id)) },
                        onOpenRelease = { id -> backStack.add(ReleaseNavKey(id)) },
                        onOpenPlaylist = { id -> backStack.add(PlaylistNavKey(id)) }
                    )
                }

                entry<MusicMapNavKey> { key ->
                    MusicMapScreen(
                        onBack = { backStack.removeLastOrNull() },
                        onArtist = { backStack.add(ArtistNavKey(it)) },
                        onPlaylist = { backStack.add(PlaylistNavKey(it)) },
                        onRelease = { backStack.add(ReleaseNavKey(it)) },
                        initialRegion = key.region
                    )
                }

                entry<SearchNavKey>(metadata = fadeThroughMetadata()) {
                    SearchScreen(
                        onOpenArtist = { id -> backStack.add(ArtistNavKey(id)) },
                        onOpenRelease = { id -> backStack.add(ReleaseNavKey(id)) },
                        onOpenPlaylist = { id -> backStack.add(PlaylistNavKey(id)) }
                    )
                }

                entry<LibraryNavKey>(metadata = fadeThroughMetadata()) {
                    LibraryScreen(
                        onOpenSettings = { backStack.add(SettingsNavKey) },
                        onOpenArtist = { id -> backStack.add(ArtistNavKey(id)) },
                        onOpenRelease = { id -> backStack.add(ReleaseNavKey(id)) },
                        onOpenPlaylist = { id -> backStack.add(PlaylistNavKey(id)) }
                    )
                }

                entry<SettingsNavKey> {
                    SettingsScreen(onBack = { backStack.removeLastOrNull() })
                }

                entry<AdminNavKey>(metadata = fadeThroughMetadata()) {
                    if (isAdmin) {
                        AdminScreen(
                            onBack = { backStack.removeLastOrNull() },
                            onOpenArtists = { backStack.add(AdminArtistsNavKey) },
                            onOpenGenres = { backStack.add(AdminGenresNavKey()) },
                            onOpenReleases = { backStack.add(AdminReleasesNavKey) }
                        )
                    }
                }

                entry<AdminArtistsNavKey> {
                    if (isAdmin) {
                        AdminArtistsScreen(
                            onBack = { backStack.removeLastOrNull() },
                            onOpenArtist = { id -> backStack.add(AdminArtistNavKey(id)) },
                            onNewArtist = { backStack.add(AdminArtistFormNavKey()) }
                        )
                    }
                }

                entry<AdminArtistNavKey> { key ->
                    if (isAdmin) {
                        AdminArtistScreen(
                            artistId = key.id,
                            saved = key.saved,
                            onBack = { backStack.removeLastOrNull() },
                            onEdit = { artist ->
                                backStack.add(AdminArtistFormNavKey(artist.id, artist.name, artist.avatarUrl))
                            },
                            onOpenRelease = { id -> backStack.add(AdminReleaseNavKey(id)) },
                            onDeleted = { backStack.removeLastOrNull() }
                        )
                    }
                }

                entry<AdminArtistFormNavKey> { key ->
                    if (isAdmin) {
                        AdminArtistFormScreen(
                            artistId = key.id,
                            name = key.name,
                            imageUrl = key.imageUrl,
                            onBack = { backStack.removeLastOrNull() },
                            onSaved = { id -> backStack.showSaved(AdminArtistNavKey(id, saved = true)) }
                        )
                    }
                }

                entry<AdminGenresNavKey> { key ->
                    if (isAdmin) {
                        AdminGenresScreen(
                            saved = key.saved,
                            onBack = { backStack.removeLastOrNull() },
                            onNewGenre = { backStack.add(AdminGenreFormNavKey()) },
                            onEditGenre = { genre -> backStack.add(AdminGenreFormNavKey(genre.id, genre.name)) }
                        )
                    }
                }

                entry<AdminGenreFormNavKey> { key ->
                    if (isAdmin) {
                        AdminGenreFormScreen(
                            genreId = key.id,
                            name = key.name,
                            onBack = { backStack.removeLastOrNull() },
                            onSaved = { backStack.showSaved(AdminGenresNavKey(saved = true)) }
                        )
                    }
                }

                entry<AdminReleasesNavKey> {
                    if (isAdmin) {
                        AdminReleasesScreen(
                            onBack = { backStack.removeLastOrNull() },
                            onOpenRelease = { id -> backStack.add(AdminReleaseNavKey(id)) },
                            onNewRelease = { backStack.add(AdminReleaseFormNavKey()) }
                        )
                    }
                }

                entry<AdminReleaseNavKey> { key ->
                    if (isAdmin) {
                        AdminReleaseScreen(
                            releaseId = key.id,
                            saved = key.saved,
                            onBack = { backStack.removeLastOrNull() },
                            onEdit = { id -> backStack.add(AdminReleaseFormNavKey(id)) },
                            onUpload = { id -> backStack.add(AdminUploadNavKey(id)) },
                            onDeleted = { backStack.removeLastOrNull() }
                        )
                    }
                }

                entry<AdminReleaseFormNavKey> { key ->
                    if (isAdmin) {
                        AdminReleaseFormScreen(
                            releaseId = key.id,
                            onBack = { backStack.removeLastOrNull() },
                            onSaved = { id -> backStack.showSaved(AdminReleaseNavKey(id, saved = true)) }
                        )
                    }
                }

                entry<AdminUploadNavKey> { key ->
                    if (isAdmin) {
                        AdminUploadScreen(
                            releaseId = key.releaseId,
                            onBack = { backStack.removeLastOrNull() },
                            onPublished = {
                                backStack.showSaved(AdminReleaseNavKey(key.releaseId, saved = true))
                            },
                            onBusyChanged = { adminBusy = it }
                        )
                    }
                }

                entry<PlayerNavKey> {
                    PlayerScreen(
                        onClose = { backStack.removeLastOrNull() },
                        onOpenArtist = { id -> backStack.add(ArtistNavKey(id)) },
                        onOpenRelease = { id -> backStack.add(ReleaseNavKey(id)) }
                    )
                }

                entry<ArtistNavKey> { key ->
                    ArtistScreen(
                        artistId = key.id,
                        onBack = { backStack.removeLastOrNull() },
                        onOpenRelease = { id -> backStack.add(ReleaseNavKey(id)) }
                    )
                }

                entry<ReleaseNavKey> { key ->
                    ReleaseScreen(
                        releaseId = key.id,
                        onBack = { backStack.removeLastOrNull() },
                        onOpenArtist = { id -> backStack.add(ArtistNavKey(id)) }
                    )
                }

                entry<PlaylistNavKey> { key ->
                    PlaylistScreen(
                        playlistId = key.id,
                        onBack = { backStack.removeLastOrNull() }
                    )
                }
            }
        )
    }
}

/**
 * Replaces a finished admin form with [key]. A covered page of the same kind is replaced too,
 * so going back skips the stale copy and the new page shows the saved notice.
 */
private fun NavBackStack<NavKey>.showSaved(key: NavKey) {
    removeLastOrNull()
    if (lastOrNull()?.let { it::class == key::class } == true) removeLastOrNull()
    add(key)
}

private const val TRANSITION_MILLIS = 300
private const val FADE_OUT_MILLIS = 105
private const val FADE_THROUGH_INITIAL_SCALE = 0.92f

@Composable
private fun AppNavDisplay(
    backStack: NavBackStack<NavKey>,
    entryProvider: (NavKey) -> NavEntry<NavKey>,
    modifier: Modifier = Modifier
) {
    val slideDistance = with(LocalDensity.current) { 30.dp.roundToPx() }

    NavDisplay(
        backStack = backStack,
        modifier = modifier,
        onBack = { backStack.removeLastOrNull() },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator()
        ),
        transitionSpec = { sharedAxisX(slideDistance) },
        popTransitionSpec = { sharedAxisX(-slideDistance) },
        predictivePopTransitionSpec = { sharedAxisX(-slideDistance) },
        entryProvider = entryProvider
    )
}

private fun sharedAxisX(slideDistance: Int): ContentTransform {
    val enter = slideInHorizontally(tween(TRANSITION_MILLIS)) { slideDistance } +
        fadeIn(tween(TRANSITION_MILLIS - FADE_OUT_MILLIS, delayMillis = FADE_OUT_MILLIS))

    val exit = slideOutHorizontally(tween(TRANSITION_MILLIS)) { -slideDistance } +
        fadeOut(tween(FADE_OUT_MILLIS))

    return enter togetherWith exit
}

private fun fadeThroughMetadata(): Map<String, Any> = NavDisplay.transitionSpec { fadeThrough() } +
    NavDisplay.popTransitionSpec { fadeThrough() } +
    NavDisplay.predictivePopTransitionSpec { fadeThrough() }

private fun fadeThrough(): ContentTransform {
    val enterSpec = tween<Float>(TRANSITION_MILLIS - FADE_OUT_MILLIS, delayMillis = FADE_OUT_MILLIS)

    val enter = fadeIn(enterSpec) + scaleIn(enterSpec, initialScale = FADE_THROUGH_INITIAL_SCALE)
    val exit = fadeOut(tween(FADE_OUT_MILLIS))

    return enter togetherWith exit
}
