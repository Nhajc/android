package com.nhajc.android.ui.playlist.playlist

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nhajc.android.data.model.CollectionType
import com.nhajc.android.data.model.LibraryException
import com.nhajc.android.data.model.PlaylistEdit
import com.nhajc.android.data.model.PlaylistError
import com.nhajc.android.data.model.PlaylistException
import com.nhajc.android.data.model.Song
import com.nhajc.android.data.repository.DownloadRepository
import com.nhajc.android.data.repository.LibraryRepository
import com.nhajc.android.data.repository.PlaylistRepository
import com.nhajc.android.data.repository.UserRepository
import com.nhajc.android.playback.PlaybackController
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel(assistedFactory = PlaylistViewModel.Factory::class)
class PlaylistViewModel @AssistedInject constructor(
    @Assisted private val playlistId: Uuid,
    private val playlistRepository: PlaylistRepository,
    private val libraryRepository: LibraryRepository,
    private val downloadRepository: DownloadRepository,
    private val playbackController: PlaybackController,
    userRepository: UserRepository
) : ViewModel() {
    private val state = MutableStateFlow(PlaylistUiState())
    private var editLoadJob: Job? = null

    val uiState: StateFlow<PlaylistUiState> = combine(
        state,
        playlistRepository.playlist(playlistId),
        playlistRepository.songs(playlistId),
        downloadRepository.progress,
        userRepository.user
    ) { current, playlist, songs, downloadProgress, user ->
        val isOwned = playlist != null && !playlist.isRemoteRemoved && playlist.owner.id == user?.id

        current.copy(
            playlist = playlist,
            songs = songs,
            downloadProgress = downloadProgress,
            isOwned = isOwned
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlaylistUiState())

    init {
        refresh()
    }

    fun refresh() {
        state.update { it.copy(error = null, favoriteError = null) }

        viewModelScope.launch {
            try {
                if (playlistRepository.playlist(playlistId).first()?.isRemoteRemoved != true) {
                    playlistRepository.refresh(playlistId)
                }
            } catch (exception: PlaylistException) {
                state.update { it.copy(error = exception.error, favoriteError = null) }
            }
        }
    }

    fun onSongClick(index: Int) {
        val id = uiState.value.playlist?.id ?: return
        viewModelScope.launch {
            playbackController.play(uiState.value.songs, index, CollectionType.PLAYLIST, id)
        }
    }

    fun onPlayClick() {
        onSongClick(0)
    }

    fun onShuffleClick() {
        val id = uiState.value.playlist?.id ?: return
        viewModelScope.launch {
            playbackController.shuffle(uiState.value.songs, CollectionType.PLAYLIST, id)
        }
    }

    fun onSaveClick() {
        val current = uiState.value
        val playlist = current.playlist

        if (playlist == null || current.isOwned || current.isUpdatingSave) {
            return
        }

        state.update { it.copy(isUpdatingSave = true, error = null, favoriteError = null) }

        viewModelScope.launch {
            try {
                if (playlist.isRemoteRemoved) {
                    playlistRepository.removeUnavailable(playlist.id)
                    state.update { it.copy(isDeleted = true) }
                } else {
                    playlistRepository.setSaved(playlist.id, !playlist.isSaved)
                }
            } catch (exception: PlaylistException) {
                state.update { it.copy(error = exception.error, favoriteError = null) }
            } finally {
                state.update { it.copy(isUpdatingSave = false) }
            }
        }
    }

    fun onFavoriteClick(song: Song) {
        viewModelScope.launch {
            try {
                libraryRepository.setFavorite(song, !song.isFavorited)
            } catch (exception: LibraryException) {
                state.update { it.copy(error = null, favoriteError = exception.error) }
            }
        }
    }

    fun onSongDownloadClick(song: Song) {
        viewModelScope.launch {
            downloadRepository.setSongDownloaded(song.id, !song.isDownloaded)
        }
    }

    fun onDownloadClick() {
        val current = uiState.value
        val playlist = current.playlist ?: return

        viewModelScope.launch {
            try {
                if (!current.isOwned && !playlist.isSaved) {
                    playlistRepository.setSaved(playlist.id, true)
                }

                downloadRepository.setPlaylistDownloaded(playlist.id, true)
            } catch (exception: PlaylistException) {
                state.update { it.copy(error = exception.error, favoriteError = null) }
            }
        }
    }

    fun onRemoveDownloadClick() {
        viewModelScope.launch { downloadRepository.setPlaylistDownloaded(playlistId, false) }
    }

    fun onEditClick() {
        val current = state.value
        if (!uiState.value.isOwned || current.isEditOpen || current.isDeleting || current.isDeleteOpen ||
            current.isSavingEdit
        ) {
            return
        }

        state.update { it.copy(isEditOpen = true) }
        loadEditor()
    }

    fun loadEditor() {
        val current = state.value
        if (!current.isEditOpen || current.loadingEdit || current.isSavingEdit || !uiState.value.isOwned) return

        state.update { it.copy(loadingEdit = true, editError = null) }
        editLoadJob = viewModelScope.launch {
            try {
                val draft = playlistRepository.beginEdit(playlistId)
                ensureActive()
                state.update {
                    it.copy(originalEdit = draft, editDraft = draft, loadingEdit = false, editNeedsReload = false)
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: PlaylistException) {
                state.update { it.copy(editError = exception.error, loadingEdit = false) }
            } catch (_: Exception) {
                state.update { it.copy(editError = PlaylistError.SERVER, loadingEdit = false) }
            }
        }
    }

    fun onEditImage(uri: Uri) = updateDraft { it.copy(image = uri) }

    fun onEditRemove(id: Uuid) = updateDraft { draft ->
        draft.copy(songs = draft.songs.filterNot { it.id == id })
    }

    fun onEditMove(id: Uuid, target: Uuid) = updateDraft { draft ->
        val from = draft.songs.indexOfFirst { it.id == id }
        val to = draft.songs.indexOfFirst { it.id == target }
        if (from < 0 || to < 0 || from == to) {
            draft
        } else {
            val songs = draft.songs.toMutableList()
            songs.add(to, songs.removeAt(from))
            draft.copy(songs = songs)
        }
    }

    fun onCopyClick() {
        if (state.value.isSavingEdit) return
        state.update { it.copy(isSavingEdit = true, error = null, favoriteError = null) }
        viewModelScope.launch {
            try {
                val copied = playlistRepository.saveCopy(playlistId)
                state.update { it.copy(copiedId = copied) }
            } catch (
                exception: PlaylistException
            ) {
                state.update { it.copy(error = exception.error, favoriteError = null) }
            } finally {
                state.update { it.copy(isSavingEdit = false) }
            }
        }
    }

    fun onEditTitleChange(title: String) = updateDraft { it.copy(title = title) }

    fun onEditPrivacyChange(isPrivate: Boolean) = updateDraft { it.copy(isPrivate = isPrivate) }

    private fun updateDraft(transform: (PlaylistEdit) -> PlaylistEdit) {
        state.update { current ->
            val draft = current.editDraft
            if (draft == null || !current.isEditOpen || current.isSavingEdit || current.loadingEdit) {
                current
            } else {
                current.copy(editDraft = transform(draft))
            }
        }
    }

    fun onEditDismiss() {
        if (state.value.isSavingEdit) return
        editLoadJob?.cancel()
        state.update { it.withClosedEditor() }
    }

    fun onEditConfirm() {
        val current = state.value
        val draft = current.editDraft ?: return
        if (!current.canSaveEdit || !uiState.value.isOwned) return

        state.update { it.copy(isSavingEdit = true, editError = null) }
        viewModelScope.launch {
            try {
                playlistRepository.updateFull(playlistId, draft)
                state.update { it.withClosedEditor() }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: PlaylistException) {
                state.update {
                    it.copy(editError = exception.error, editNeedsReload = exception.error == PlaylistError.CONFLICT)
                }
            } catch (_: Exception) {
                state.update { it.copy(editError = PlaylistError.SERVER) }
            } finally {
                state.update { it.copy(isSavingEdit = false) }
            }
        }
    }

    private fun PlaylistUiState.withClosedEditor() = copy(
        isEditOpen = false,
        originalEdit = null,
        editDraft = null,
        loadingEdit = false,
        editNeedsReload = false,
        editError = null
    )

    fun onDeleteClick() {
        if (!uiState.value.isOwned || state.value.isEditOpen || state.value.isSavingEdit) {
            return
        }
        state.update { it.copy(isDeleteOpen = true) }
    }

    fun onDeleteDismiss() {
        if (state.value.isDeleting) {
            return
        }

        state.update { it.copy(isDeleteOpen = false) }
    }

    fun onDeleteConfirm() {
        if (!uiState.value.isOwned || !state.value.isDeleteOpen || state.value.isDeleting || state.value.isSavingEdit) {
            return
        }

        state.update { it.copy(isDeleting = true, error = null, favoriteError = null) }

        viewModelScope.launch {
            try {
                playlistRepository.delete(playlistId)
                state.update { it.copy(isDeleteOpen = false, isDeleted = true) }
            } catch (exception: PlaylistException) {
                state.update { it.copy(isDeleteOpen = false, error = exception.error, favoriteError = null) }
            } finally {
                state.update { it.copy(isDeleting = false) }
            }
        }
    }

    fun onErrorShown() {
        state.update { it.copy(error = null, favoriteError = null) }
    }

    @AssistedFactory
    interface Factory {
        fun create(playlistId: Uuid): PlaylistViewModel
    }
}
