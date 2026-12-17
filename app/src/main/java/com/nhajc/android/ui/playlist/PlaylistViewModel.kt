package com.nhajc.android.ui.playlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nhajc.android.data.model.AppError
import com.nhajc.android.data.model.AppException
import com.nhajc.android.data.model.PlaySource
import com.nhajc.android.data.model.PlaySourceType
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
        state.update { it.copy(error = null) }

        viewModelScope.launch {
            try {
                if (playlistRepository.playlist(playlistId).first()?.isRemoteRemoved != true) {
                    playlistRepository.refresh(playlistId)
                }
            } catch (exception: AppException) {
                state.update { it.copy(error = exception.error) }
            }
        }
    }

    fun onSongClick(index: Int) {
        val id = uiState.value.playlist?.id ?: return
        viewModelScope.launch {
            playbackController.play(uiState.value.songs, index, PlaySource(PlaySourceType.PLAYLIST, id))
        }
    }

    fun onPlayClick() {
        onSongClick(0)
    }

    fun onShuffleClick() {
        val id = uiState.value.playlist?.id ?: return
        viewModelScope.launch {
            playbackController.shuffle(uiState.value.songs, PlaySource(PlaySourceType.PLAYLIST, id))
        }
    }

    fun onSaveClick() {
        val current = uiState.value
        val playlist = current.playlist

        if (playlist == null || current.isOwned || current.isUpdatingSave) {
            return
        }

        state.update { it.copy(isUpdatingSave = true, error = null) }

        viewModelScope.launch {
            try {
                if (playlist.isRemoteRemoved) {
                    playlistRepository.removeUnavailable(playlist.id)
                    state.update { it.copy(isDeleted = true) }
                } else {
                    playlistRepository.setSaved(playlist.id, !playlist.isSaved)
                }
            } catch (exception: AppException) {
                state.update { it.copy(error = exception.error) }
            } finally {
                state.update { it.copy(isUpdatingSave = false) }
            }
        }
    }

    fun onFavoriteClick(song: Song) {
        viewModelScope.launch {
            try {
                libraryRepository.setFavorite(song, !song.isFavorited)
            } catch (exception: AppException) {
                state.update { it.copy(error = exception.error) }
            }
        }
    }

    fun onSongDownloadClick(song: Song) {
        viewModelScope.launch {
            downloadRepository.setSongDownloaded(song.id, song.fileQuality == null)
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
            } catch (exception: AppException) {
                state.update { it.copy(error = exception.error) }
            }
        }
    }

    fun onRemoveDownloadClick() {
        viewModelScope.launch { downloadRepository.setPlaylistDownloaded(playlistId, false) }
    }

    fun onEditClick() {
        val current = uiState.value
        val playlist = current.playlist ?: return
        val draft = state.value
        if (!current.isOwned || draft.isDeleting || draft.isDeleteOpen || draft.isSavingEdit) {
            return
        }

        state.update {
            it.copy(
                isEditOpen = true,
                editTitle = playlist.title,
                editIsPrivate = playlist.isPrivate,
                editDraft = null,
                loadingEdit = true,
                editError = null
            )
        }
        loadEditor()
    }

    fun loadEditor() {
        if (state.value.isSavingEdit || !uiState.value.isOwned) return
        state.update { it.copy(loadingEdit = true, editError = null) }
        viewModelScope.launch {
            try {
                val draft = playlistRepository.beginEdit(playlistId)
                state.update { it.copy(editDraft = draft, editTitle = draft.title, editIsPrivate = draft.isPrivate) }
            } catch (
                exception: AppException
            ) {
                state.update { it.copy(editError = exception.error) }
            } finally {
                state.update { it.copy(loadingEdit = false) }
            }
        }
    }

    fun onEditImage(uri: android.net.Uri?) {
        if (state.value.isSavingEdit) return
        state.update { it.copy(editDraft = it.editDraft?.copy(image = uri)) }
    }

    fun onEditRemove(id: Uuid) {
        if (state.value.isSavingEdit) return
        state.update {
            it.copy(
                editDraft = it.editDraft?.let { draft ->
                    draft.copy(
                        songs = draft.songs.filterNot { song ->
                            song.id ==
                                id
                        }
                    )
                }
            )
        }
    }

    fun onEditMove(id: Uuid, target: Uuid) {
        if (state.value.isSavingEdit) return
        state.update { current ->
            val draft = current.editDraft ?: return@update current
            val songs = draft.songs.toMutableList()
            val from = songs.indexOfFirst { it.id == id }
            val to = songs.indexOfFirst { it.id == target }
            if (from >= 0 && to >= 0 && from != to) songs.add(to, songs.removeAt(from))
            current.copy(editDraft = draft.copy(songs = songs))
        }
    }

    fun onCopyClick() {
        if (state.value.isSavingEdit) return
        state.update { it.copy(isSavingEdit = true, error = null) }
        viewModelScope.launch {
            try {
                val copied = playlistRepository.saveCopy(playlistId)
                state.update { it.copy(copiedId = copied) }
            } catch (
                exception: AppException
            ) {
                state.update { it.copy(error = exception.error) }
            } finally {
                state.update { it.copy(isSavingEdit = false) }
            }
        }
    }

    fun onEditTitleChange(title: String) {
        state.update {
            if (it.isEditOpen && !it.isSavingEdit) it.copy(editTitle = title, editError = null) else it
        }
    }

    fun onEditPrivacyChange(isPrivate: Boolean) {
        state.update {
            if (it.isEditOpen && !it.isSavingEdit) it.copy(editIsPrivate = isPrivate, editError = null) else it
        }
    }

    fun onEditDismiss() {
        state.update { if (it.isSavingEdit) it else it.copy(isEditOpen = false, editError = null) }
    }

    fun onEditConfirm() {
        val current = uiState.value
        val draft = state.value
        val playlist = current.playlist ?: return
        if (!draft.isEditOpen || draft.isSavingEdit || draft.loadingEdit || draft.editDraft == null) {
            return
        }
        if (!current.isOwned) {
            state.update { it.copy(editError = AppError.FORBIDDEN) }
            return
        }

        val title = draft.editTitle.trim()
        if (title.isEmpty() || title.length > 255) {
            state.update { it.copy(editError = AppError.INVALID_INPUT) }
            return
        }

        state.update { it.copy(isSavingEdit = true, editError = null) }
        viewModelScope.launch {
            try {
                playlistRepository.updateFull(
                    playlist.id,
                    draft.editDraft.copy(title = title, isPrivate = draft.editIsPrivate)
                )
                state.update { it.copy(isEditOpen = false, editError = null) }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: AppException) {
                state.update { it.copy(editError = exception.error) }
            } catch (exception: Exception) {
                state.update { it.copy(editError = AppError.SERVER) }
            } finally {
                state.update { it.copy(isSavingEdit = false) }
            }
        }
    }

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

        state.update { it.copy(isDeleting = true, error = null) }

        viewModelScope.launch {
            try {
                playlistRepository.delete(playlistId)
                state.update { it.copy(isDeleteOpen = false, isDeleted = true) }
            } catch (exception: AppException) {
                state.update { it.copy(isDeleteOpen = false, error = exception.error) }
            } finally {
                state.update { it.copy(isDeleting = false) }
            }
        }
    }

    fun onErrorShown() {
        state.update { it.copy(error = null) }
    }

    @AssistedFactory
    interface Factory {
        fun create(playlistId: Uuid): PlaylistViewModel
    }
}
