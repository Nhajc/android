package com.nhajc.android.ui.musicmap

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nhajc.android.data.model.AppError
import com.nhajc.android.data.model.AppException
import com.nhajc.android.data.model.MusicArtistLink
import com.nhajc.android.data.model.MusicMapCandidate
import com.nhajc.android.data.model.MusicMapDetail
import com.nhajc.android.data.model.MusicMapOverview
import com.nhajc.android.data.model.MusicMapPreferences
import com.nhajc.android.data.model.MusicRegion
import com.nhajc.android.data.model.UserRole
import com.nhajc.android.data.repository.MusicMapRepository
import com.nhajc.android.data.repository.UserRepository
import com.nhajc.android.playback.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class MusicMapUiState(
    val regions: List<MusicRegion> = emptyList(),
    val selected: String = "VN",
    val days: Int = 7,
    val listMode: Boolean = false,
    val query: String = "",
    val tab: Int = 0,
    val overview: MusicMapOverview? = null,
    val detail: MusicMapDetail? = null,
    val preferences: MusicMapPreferences? = null,
    val preferencesOpen: Boolean = false,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val error: AppError? = null,
    val isAdmin: Boolean = false,
    val candidateType: String = "artist",
    val candidateQuery: String = "",
    val candidates: List<MusicMapCandidate> = emptyList(),
    val searching: Boolean = false,
    val editorArtist: MusicMapCandidate? = null,
    val editorLink: Uuid? = null,
    val editorKind: String = "BASE",
    val editorNote: String = ""
)

@HiltViewModel
class MusicMapViewModel @Inject constructor(
    private val repository: MusicMapRepository,
    private val playback: PlaybackController,
    users: UserRepository
) : ViewModel() {
    private val mutable = MutableStateFlow(MusicMapUiState())
    val state = mutable.asStateFlow()
    private var readJob: Job? = null
    private var searchJob: Job? = null
    private var regionInitialized = false

    fun initializeRegion(code: String) {
        if (regionInitialized) return
        regionInitialized = true
        if (code != "VN") select(code)
    }

    init {
        viewModelScope.launch {
            mutable.update { it.copy(regions = repository.regions()) }
            refresh()
        }
        viewModelScope.launch {
            repository.preferences.collect { pref ->
                mutable.update { it.copy(preferences = pref) }
            }
        }
        viewModelScope.launch {
            users.user.collect { user ->
                mutable.update { it.copy(isAdmin = user?.role == UserRole.ADMIN) }
            }
        }
    }

    fun query(value: String) {
        mutable.update { it.copy(query = value) }
    }

    fun listMode(value: Boolean) {
        mutable.update { it.copy(listMode = value) }
    }

    fun tab(value: Int) {
        mutable.update { it.copy(tab = value) }
        if (value == 3) searchCandidates(state.value.candidateQuery)
    }

    fun select(code: String) {
        if (state.value.busy) return
        mutable.update { it.copy(selected = code, detail = null, tab = if (code == "VN") 0 else it.tab, error = null) }
        refresh()
    }

    fun period(days: Int) {
        if (state.value.busy || days !in listOf(7, 30)) return
        mutable.update { it.copy(days = days, detail = null) }
        refresh()
    }

    fun refresh() {
        if (state.value.busy) return
        readJob?.cancel()
        val selected = state.value.selected
        val days = state.value.days
        mutable.update { it.copy(loading = true, error = null) }
        readJob = viewModelScope.launch {
            try {
                var overview = repository.overview(days)
                val detail = try {
                    repository.detail(selected, days, overview.snapshotId)
                } catch (
                    error: AppException
                ) {
                    if (error.error != AppError.CONFLICT) throw error
                    overview = repository.overview(days)
                    repository.detail(selected, days, overview.snapshotId)
                }
                mutable.update { it.copy(overview = overview, detail = detail) }
            } catch (
                error: CancellationException
            ) {
                throw error
            } catch (
                error: Exception
            ) {
                mutable.update { it.copy(error = error.asMapError()) }
            } finally {
                if (currentCoroutineContext().isActive) mutable.update { it.copy(loading = false) }
            }
        }
    }

    fun preferences(open: Boolean) {
        if (state.value.busy) return
        mutable.update { it.copy(preferencesOpen = open, error = null) }
        if (open) {
            viewModelScope.launch {
                try {
                    repository.refreshPreferences()
                } catch (
                    error: CancellationException
                ) {
                    throw error
                } catch (error: Exception) {
                    mutable.update { it.copy(error = error.asMapError()) }
                }
            }
        }
    }

    fun savePreferences(enabled: Boolean, code: String?) = operation {
        repository.setPreferences(enabled, code)
        mutable.update { it.copy(preferencesOpen = false) }
    }

    fun play(index: Int) {
        val songs = state.value.detail?.songs.orEmpty()
        if (songs.isNotEmpty()) viewModelScope.launch { playback.play(songs, index) }
    }

    fun candidateType(type: String) {
        searchJob?.cancel()
        mutable.update { it.copy(candidateType = type, candidateQuery = "", candidates = emptyList()) }
        searchCandidates("")
    }

    fun searchCandidates(query: String) {
        searchJob?.cancel()
        mutable.update { it.copy(candidateQuery = query, searching = true) }
        val type = state.value.candidateType
        searchJob = viewModelScope.launch {
            try {
                delay(300)
                val items = repository.candidates(type, query)
                mutable.update { it.copy(candidates = items) }
            } catch (
                error: CancellationException
            ) {
                throw error
            } catch (
                error: Exception
            ) {
                mutable.update { it.copy(error = error.asMapError()) }
            } finally {
                if (currentCoroutineContext().isActive) mutable.update { it.copy(searching = false) }
            }
        }
    }

    fun editArtist(candidate: MusicMapCandidate?, link: MusicArtistLink? = null) {
        if (state.value.busy) return
        mutable.update {
            it.copy(
                editorArtist = candidate,
                editorLink = link?.linkId,
                editorKind = link?.kind ?: "BASE",
                editorNote = link?.note.orEmpty(),
                error = null
            )
        }
    }

    fun kind(value: String) {
        mutable.update { it.copy(editorKind = value) }
    }

    fun note(value: String) {
        mutable.update { it.copy(editorNote = value) }
    }

    fun saveArtist() {
        val s = state.value
        val artist = s.editorArtist ?: return
        if (s.editorNote.trim().length !in 1..500) return
        operation {
            repository.assignArtist(s.selected, artist.id, s.editorKind, s.editorNote, s.editorLink)
            mutable.update { it.copy(editorArtist = null) }
        }
    }

    fun removeArtist(link: Uuid) = operation { repository.removeArtist(link) }

    fun addPlaylist(id: Uuid) {
        val ids = state.value.detail?.playlists.orEmpty().map { it.id }
        if (id in ids) return
        operation { repository.playlists(state.value.selected, ids + id) }
    }

    fun removePlaylist(id: Uuid) {
        val ids = state.value.detail?.playlists.orEmpty().map { it.id }.filterNot { it == id }
        operation { repository.playlists(state.value.selected, ids) }
    }

    fun movePlaylist(id: Uuid, offset: Int) {
        val ids = state.value.detail?.playlists.orEmpty().map { it.id }.toMutableList()
        val index = ids.indexOf(id)
        if (index < 0 || index + offset !in ids.indices) return
        ids.add(index + offset, ids.removeAt(index))
        operation { repository.playlists(state.value.selected, ids) }
    }

    fun rebuild() = operation { repository.rebuild() }

    private fun operation(block: suspend () -> Unit) {
        if (state.value.busy) return
        readJob?.cancel()
        mutable.update { it.copy(busy = true, loading = false, error = null) }
        viewModelScope.launch {
            var success = false
            try {
                block()
                success = true
            } catch (
                error: CancellationException
            ) {
                throw error
            } catch (
                error: Exception
            ) {
                mutable.update { it.copy(error = error.asMapError()) }
            } finally {
                mutable.update { it.copy(busy = false) }
            }
            if (success) refresh()
        }
    }
}

private fun Exception.asMapError() = (this as? AppException)?.error ?: AppError.SERVER
