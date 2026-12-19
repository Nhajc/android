package com.nhajc.android.ui.admin.genreform

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nhajc.android.data.model.AdminError
import com.nhajc.android.data.model.AdminException
import com.nhajc.android.data.model.AdminValidation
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
class AdminGenreFormViewModel @Inject constructor(private val repository: AdminRepository) : ViewModel() {
    private val state = MutableStateFlow(AdminGenreFormUiState())
    val uiState = state.asStateFlow()
    private var started = false
    private var genreId: Uuid? = null

    /** Fills the form once; [id] is null for a new genre. */
    fun start(id: Uuid?, name: String) {
        if (started) return
        started = true
        genreId = id
        state.update { it.copy(editing = id != null, name = name) }
    }

    fun onNameChange(value: String) = state.update { it.copy(name = value, error = null) }

    fun save() {
        val snapshot = state.value
        if (snapshot.busy) return
        AdminValidation.name(snapshot.name, 100)?.let { invalid ->
            state.update { it.copy(error = invalid) }
            return
        }
        state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val id = genreId
                if (id != null) {
                    repository.updateGenre(id, snapshot.name)
                } else {
                    repository.createGenre(snapshot.name)
                }
                state.update { it.copy(saved = true) }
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
