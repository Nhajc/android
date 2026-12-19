package com.nhajc.android.ui.admin.upload

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nhajc.android.data.model.AdminError
import com.nhajc.android.data.model.AdminException
import com.nhajc.android.data.model.AdminValidation
import com.nhajc.android.data.model.ArtistSummary
import com.nhajc.android.data.model.UploadQueueItem
import com.nhajc.android.data.model.UploadStatus
import com.nhajc.android.data.repository.AdminRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@HiltViewModel
class AdminUploadViewModel @Inject constructor(private val repository: AdminRepository) : ViewModel() {
    private val state = MutableStateFlow(AdminUploadUiState())
    val uiState = state.asStateFlow()
    private var releaseId: Uuid? = null
    private var loadJob: Job? = null
    private var pickerJob: Job? = null

    fun start(id: Uuid) {
        if (releaseId != null) return
        releaseId = id
        loadRelease()
    }

    fun retry() = if (state.value.reviewing) refreshReview() else loadRelease()

    fun selectAudioFiles(uris: List<Uri>) {
        if (uris.isEmpty() || state.value.reviewing) return
        runOperation {
            val existing = state.value.queue.map { it.file.uri }.toSet()
            val selected = mutableListOf<UploadQueueItem>()
            var error: AdminError? = null
            for (uri in uris.distinct().filterNot { it in existing }) {
                try {
                    val file = repository.inspectFile(uri, false)
                    val title = file.name.substringBeforeLast('.').trim().ifBlank { file.name }.take(255)
                    selected += UploadQueueItem(
                        file = file,
                        title = title,
                        artists = state.value.release?.release?.artists.orEmpty()
                    )
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    error = exception.adminError()
                }
            }
            state.update { it.copy(queue = it.queue + selected, error = error) }
        }
    }

    fun onTitleChange(id: Uuid, title: String) = updateQueue { item ->
        if (item.id == id && item.status in listOf(UploadStatus.WAITING, UploadStatus.DONE)) {
            item.copy(title = title)
        } else {
            item
        }
    }

    fun onDescriptionChange(id: Uuid, value: String) = updateEditing { item ->
        if (item.id == id) item.copy(description = value) else item
    }

    fun removeQueued(id: Uuid) = state.update { it.copy(queue = it.queue.filterNot { item -> item.id == id }) }

    fun retryQueued(id: Uuid) = updateQueue { item ->
        if (item.id == id && item.status == UploadStatus.FAILED) {
            item.copy(status = UploadStatus.WAITING, error = null, progress = null)
        } else {
            item
        }
    }

    fun startQueue() {
        val snapshot = state.value
        val releaseId = snapshot.release?.release?.id ?: return
        val waiting = snapshot.queue.filter { it.status == UploadStatus.WAITING }
        if (waiting.isEmpty()) return
        if (waiting.any { AdminValidation.name(it.title) != null }) {
            state.update { it.copy(error = AdminError.INVALID_INPUT) }
            return
        }
        runOperation {
            UploadQueueRunner().run(
                waiting,
                { item, progress, processing -> repository.stageSong(releaseId, item.file, progress, processing) },
                { item -> updateQueue { old -> if (old.id == item.id) item else old } },
                { item, prepared ->
                    item.copy(
                        status = UploadStatus.DONE,
                        progress = 1f,
                        uploadedId = prepared.id,
                        durationSeconds = prepared.durationSeconds
                    )
                }
            )
            // Refresh the baseline before reviewing; staged audio is not in this list.
            try {
                val refreshed = repository.getRelease(releaseId)
                state.update { it.copy(release = refreshed) }
                if (state.value.queue.all { it.status == UploadStatus.DONE }) reviewUploads()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                state.update { it.copy(error = exception.adminError()) }
            }
        }
    }

    fun reviewUploads() {
        val snapshot = state.value
        val uploaded = snapshot.queue.filter { it.uploadedId != null }
        if (uploaded.isEmpty()) return
        val ids = snapshot.release?.songs.orEmpty().map { it.id } + uploaded.map { requireNotNull(it.uploadedId) }
        val order = snapshot.reviewOrder.filter { it in ids } + ids.filterNot { it in snapshot.reviewOrder }
        state.update {
            it.copy(
                reviewing = true,
                reviewOrder = order,
                editingUpload = uploaded.first().id,
                pickerQuery = "",
                pickerArtists = emptyList(),
                error = null
            )
        }
        searchArtists(0)
    }

    fun closeReview() = state.update { it.copy(reviewing = false, editingUpload = null, error = null) }

    fun editUpload(id: Uuid?) {
        state.update { it.copy(editingUpload = id, pickerQuery = "", pickerArtists = emptyList()) }
        if (id != null) searchArtists(0)
    }

    fun onAddArtist(artist: ArtistSummary) = updateEditing { item ->
        if (item.artists.size < MAX_ARTISTS && item.artists.none { it.id == artist.id }) {
            item.copy(artists = item.artists + artist)
        } else {
            item
        }
    }

    fun onRemoveArtist(id: Uuid) = updateEditing { item -> item.copy(artists = item.artists.filterNot { it.id == id }) }

    fun onMoveArtist(id: Uuid, offset: Int) = updateEditing { item ->
        val credits = item.artists.toMutableList()
        val from = credits.indexOfFirst { it.id == id }
        val to = from + offset
        if (from in credits.indices && to in credits.indices) credits.add(to, credits.removeAt(from))
        item.copy(artists = credits)
    }

    fun onPickerQueryChange(value: String) {
        state.update {
            it.copy(pickerQuery = value, pickerArtists = emptyList(), morePickerArtists = false, error = null)
        }
        searchArtists(0, SEARCH_DELAY_MILLIS)
    }

    fun loadMoreArtists() = searchArtists(state.value.pickerPage + 1)

    fun moveSong(id: Uuid, targetId: Uuid) = state.update {
        val order = it.reviewOrder.toMutableList()
        val from = order.indexOf(id)
        val to = order.indexOf(targetId)
        if (from >= 0 && to >= 0 && from != to) order.add(to, order.removeAt(from))
        it.copy(reviewOrder = order)
    }

    fun saveUploads() {
        val snapshot = state.value
        val releaseId = snapshot.release?.release?.id ?: return
        val uploaded = snapshot.queue.filter { it.uploadedId != null }
        val invalid = uploaded.any {
            AdminValidation.name(it.title) != null || it.description.length > MAX_DESCRIPTION ||
                it.artists.isEmpty() || it.artists.size > MAX_ARTISTS
        }
        if (uploaded.isEmpty() || invalid) {
            state.update { it.copy(error = AdminError.INVALID_INPUT) }
            return
        }
        runOperation {
            repository.saveUploads(releaseId, uploaded, snapshot.reviewOrder)
            // Clear consumed IDs before leaving so a retry never repeats publication.
            state.update {
                it.copy(queue = emptyList(), reviewOrder = emptyList(), editingUpload = null, published = true)
            }
        }
    }

    fun onDiscardRequest(show: Boolean) = state.update { it.copy(confirmDiscard = show) }

    fun discardUploads() {
        val snapshot = state.value
        val releaseId = snapshot.release?.release?.id ?: return
        runOperation {
            snapshot.queue.mapNotNull { it.uploadedId }.forEach { repository.discardUpload(releaseId, it) }
            state.update {
                it.copy(
                    queue = emptyList(),
                    reviewOrder = emptyList(),
                    editingUpload = null,
                    confirmDiscard = false,
                    discarded = true
                )
            }
        }
    }

    private fun loadRelease() {
        val id = releaseId ?: return
        if (state.value.busy) return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            state.update { it.copy(loading = it.release == null, error = null) }
            try {
                val release = repository.getRelease(id)
                state.update { it.copy(release = release) }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                state.update { it.copy(error = exception.adminError()) }
            } finally {
                if (currentCoroutineContext().isActive) state.update { it.copy(loading = false) }
            }
        }
    }

    private fun refreshReview() {
        val id = releaseId ?: return
        runOperation {
            val refreshed = repository.getRelease(id)
            val uploadedIds = state.value.queue.mapNotNull { it.uploadedId }
            if (uploadedIds.isNotEmpty() && refreshed.songs.map { it.id }.containsAll(uploadedIds)) {
                state.update {
                    it.copy(
                        release = refreshed,
                        queue = emptyList(),
                        reviewOrder = emptyList(),
                        editingUpload = null,
                        published = true
                    )
                }
            } else {
                state.update { it.copy(release = refreshed) }
                reviewUploads()
            }
        }
    }

    private fun updateQueue(change: (UploadQueueItem) -> UploadQueueItem) =
        state.update { it.copy(queue = it.queue.map(change)) }

    private fun updateEditing(change: (UploadQueueItem) -> UploadQueueItem) = state.update {
        it.copy(
            queue = it.queue.map { item -> if (item.id == it.editingUpload) change(item) else item },
            error = null
        )
    }

    private fun searchArtists(page: Int, wait: Long = 0) {
        pickerJob?.cancel()
        val keyword = state.value.pickerQuery.trim()
        if (keyword.length > QUERY_LIMIT) {
            state.update { it.copy(loadingPicker = false, error = AdminError.INVALID_INPUT) }
            return
        }
        pickerJob = viewModelScope.launch {
            state.update { it.copy(loadingPicker = true, error = null) }
            try {
                delay(wait)
                val result = repository.findArtists(keyword, page)
                currentCoroutineContext().ensureActive()
                state.update {
                    val loaded = if (page == 0) emptyList() else it.pickerArtists
                    it.copy(
                        pickerArtists = (loaded + result.content).distinctBy { artist -> artist.id },
                        pickerPage = page,
                        morePickerArtists = result.hasNext
                    )
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                state.update { it.copy(error = exception.adminError()) }
            } finally {
                if (currentCoroutineContext().isActive) state.update { it.copy(loadingPicker = false) }
            }
        }
    }

    private fun runOperation(action: suspend () -> Unit) {
        if (state.value.busy) return
        state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                action()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                state.update { it.copy(error = exception.adminError()) }
            } finally {
                state.update { it.copy(busy = false) }
            }
        }
    }
}

/** Two workers hold their slots through HTTP upload AND server-side processing. */
private class UploadQueueRunner(private val retryDelayMillis: Long = 2_000) {
    suspend fun <T> run(
        items: List<UploadQueueItem>,
        upload: suspend (UploadQueueItem, (Float?) -> Unit, () -> Unit) -> T,
        update: (UploadQueueItem) -> Unit,
        complete: (UploadQueueItem, T) -> UploadQueueItem
    ) = coroutineScope {
        val pending = Channel<UploadQueueItem>(Channel.UNLIMITED)
        items.filter { it.status == UploadStatus.WAITING }.forEach { pending.trySend(it).getOrThrow() }
        pending.close()
        repeat(2) {
            launch {
                for (original in pending) {
                    var busyRetries = 0
                    while (true) {
                        update(original.copy(status = UploadStatus.UPLOADING, progress = 0f))
                        try {
                            val result = upload(
                                original,
                                { progress ->
                                    update(original.copy(status = UploadStatus.UPLOADING, progress = progress))
                                },
                                { update(original.copy(status = UploadStatus.PROCESSING, progress = 1f)) }
                            )
                            update(complete(original, result))
                            break
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (exception: Exception) {
                            val error = exception.adminError()
                            // HTTP 429 guarantees this request was not processed.
                            // Never automatically replay an ambiguous network failure.
                            if (error == AdminError.BUSY && busyRetries++ < 3) {
                                update(original.copy(status = UploadStatus.WAITING))
                                delay(retryDelayMillis)
                            } else {
                                update(original.copy(status = UploadStatus.FAILED, error = error))
                                break
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun Exception.adminError() = (this as? AdminException)?.error ?: AdminError.SERVER

private const val MAX_ARTISTS = 20
private const val MAX_DESCRIPTION = 4000
private const val QUERY_LIMIT = 100
private const val SEARCH_DELAY_MILLIS = 350L
