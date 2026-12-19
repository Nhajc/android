package com.nhajc.android.ui.admin.artistform

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nhajc.android.data.model.AdminError
import com.nhajc.android.data.model.AdminException
import com.nhajc.android.data.model.AdminValidation
import com.nhajc.android.data.model.ArtistDraft
import com.nhajc.android.data.repository.AdminRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class AdminArtistFormViewModel @Inject constructor(private val repository: AdminRepository) : ViewModel() {
    private val state = MutableStateFlow(AdminArtistFormUiState())
    val uiState = state.asStateFlow()
    private var started = false
    private var artistId: Uuid? = null

    /** Fills the form once; [id] is null for a new artist. */
    fun start(id: Uuid?, name: String, imageUrl: String?) {
        if (started) return
        started = true
        artistId = id
        state.update {
            it.copy(editing = id != null, currentImageUrl = imageUrl, draft = ArtistDraft(name))
        }
    }

    fun onNameChange(value: String) = state.update { it.copy(draft = it.draft.copy(name = value), error = null) }

    fun onImageSelected(uri: Uri) = runOperation {
        val file = repository.inspectFile(uri, true)
        state.update { it.copy(draft = it.draft.copy(image = file)) }
    }

    fun onImageRemoved() = state.update { it.copy(draft = it.draft.copy(image = null), error = null) }

    fun save() {
        val draft = state.value.draft
        AdminValidation.name(draft.name)?.let { invalid ->
            state.update { it.copy(error = invalid) }
            return
        }
        runOperation {
            val id = artistId
            if (id != null) {
                repository.updateArtist(id, draft)
                repository.refreshArtistCache(id)
                state.update { it.copy(savedId = id) }
            } else {
                val artist = repository.createArtist(draft)
                state.update { it.copy(savedId = artist.id) }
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
                state.update { it.copy(error = (exception as? AdminException)?.error ?: AdminError.SERVER) }
            } finally {
                state.update { it.copy(busy = false) }
            }
        }
    }
}
