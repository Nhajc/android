package com.nhajc.android.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nhajc.android.data.model.AppError
import com.nhajc.android.data.model.AppException
import com.nhajc.android.data.model.HomeContent
import com.nhajc.android.data.model.LibraryTab
import com.nhajc.android.data.repository.HomeRepository
import com.nhajc.android.data.repository.MusicMapRepository
import com.nhajc.android.data.repository.SettingsRepository
import com.nhajc.android.data.repository.UserRepository
import com.nhajc.android.playback.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: HomeRepository,
    private val settings: SettingsRepository,
    private val playback: PlaybackController,
    users: UserRepository,
    private val musicMap: MusicMapRepository
) : ViewModel() {
    private val state = MutableStateFlow(HomeUiState())
    private var refreshJob: Job? = null
    private var playJob: Job? = null
    private var mapJob: Job? = null
    private var actor: Uuid? = null

    val uiState = combine(
        state,
        users.user,
        repository.content.catch { exception ->
            if (exception is CancellationException) throw exception
            state.update { it.copy(error = AppError.SERVER) }
            emit(HomeContent())
        }
    ) { current, user, content ->
        current.copy(user = user, content = content)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        viewModelScope.launch {
            users.user.map { it?.id }.distinctUntilChanged().collect { id ->
                refreshJob?.cancel()
                playJob?.cancel()
                mapJob?.cancel()
                actor = id
                state.value = HomeUiState()
                if (id != null) refresh()
            }
        }
    }

    fun refresh() {
        refreshMusicMap()
        if (actor == null || refreshJob?.isActive == true) return
        state.update { it.copy(isRefreshing = true, error = null) }
        refreshJob = viewModelScope.launch {
            try {
                repository.refresh()
                currentCoroutineContext().ensureActive()
                state.update { it.copy(isRefreshing = false) }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                currentCoroutineContext().ensureActive()
                state.update {
                    it.copy(
                        isRefreshing = false,
                        error = (exception as? AppException)?.error ?: AppError.SERVER
                    )
                }
            }
        }
    }

    fun refreshMusicMap() {
        val owner = actor ?: return
        if (mapJob?.isActive == true) return
        state.update { it.copy(musicMap = it.musicMap.copy(loading = true, error = null)) }
        mapJob = viewModelScope.launch {
            try {
                val regions = musicMap.regions()
                currentCoroutineContext().ensureActive()
                if (actor != owner) return@launch
                state.update { it.copy(musicMap = it.musicMap.copy(regions = regions)) }
                var overview = musicMap.overview(7)
                val detail = try {
                    musicMap.detail("VN", 7, overview.snapshotId)
                } catch (error: AppException) {
                    if (error.error != AppError.CONFLICT) throw error
                    overview = musicMap.overview(7)
                    musicMap.detail("VN", 7, overview.snapshotId)
                }
                currentCoroutineContext().ensureActive()
                if (actor != owner) return@launch
                state.update {
                    it.copy(
                        musicMap = it.musicMap.copy(
                            overview = overview,
                            songs = detail.songs.take(3),
                            loading = false
                        )
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                currentCoroutineContext().ensureActive()
                if (actor == owner) {
                    state.update {
                        it.copy(
                            musicMap = it.musicMap.copy(
                                loading = false,
                                error = (error as? AppException)?.error ?: AppError.SERVER
                            )
                        )
                    }
                }
            }
        }
    }

    fun playMapSong(id: Uuid) {
        if (playJob?.isActive == true) return
        val songs = state.value.musicMap.songs
        val index = songs.indexOfFirst { it.id == id }
        if (index < 0) return
        playJob = viewModelScope.launch {
            try {
                playback.play(songs, index)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                state.update {
                    it.copy(musicMap = it.musicMap.copy(error = (error as? AppException)?.error ?: AppError.SERVER))
                }
            }
        }
    }

    fun openLibrary(tab: LibraryTab, navigate: () -> Unit) {
        viewModelScope.launch {
            try {
                settings.setLibraryTab(tab)
                navigate()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                state.update { it.copy(error = AppError.SERVER) }
            }
        }
    }

    fun playFavorite(id: Uuid) {
        if (playJob?.isActive == true) return
        val songs = uiState.value.content.favorites
        val index = songs.indexOfFirst { it.id == id }
        if (index < 0) return
        playJob = viewModelScope.launch {
            try {
                playback.play(songs, index)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                state.update { it.copy(error = (exception as? AppException)?.error ?: AppError.SERVER) }
            }
        }
    }
}
