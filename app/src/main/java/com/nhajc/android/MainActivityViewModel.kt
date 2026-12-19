package com.nhajc.android

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nhajc.android.data.model.LibraryException
import com.nhajc.android.data.model.MusicMapException
import com.nhajc.android.data.repository.LibraryRepository
import com.nhajc.android.data.repository.MusicMapRepository
import com.nhajc.android.data.repository.SettingsRepository
import com.nhajc.android.data.repository.UserRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "MainActivityViewModel"

@HiltViewModel
class MainActivityViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
    private val userRepository: UserRepository,
    libraryRepository: LibraryRepository,
    private val musicMapRepository: MusicMapRepository
) : ViewModel() {
    val uiState: StateFlow<MainActivityUiState> = combine(
        settingsRepository.themeMode,
        userRepository.isLoggedIn
    ) { themeMode, isLoggedIn ->
        MainActivityUiState.Success(themeMode, isLoggedIn)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MainActivityUiState.Loading)

    init {
        viewModelScope.launch {
            userRepository.activeAccountId.collectLatest { accountId ->
                if (accountId != null) {
                    try {
                        libraryRepository.sync()
                    } catch (exception: LibraryException) {
                        Log.w(TAG, "Library sync failed", exception)
                    }
                }
            }
        }
    }

    // The Activity's STARTED lifecycle owns and cancels this collector and its HTTP calls.
    suspend fun observeMusicMapSync() {
        merge(
            userRepository.activeAccountId,
            musicMapRepository.syncRequests.map { userRepository.activeAccountId.first() }
        ).collectLatest { accountId ->
            if (accountId != null) {
                try {
                    musicMapRepository.sync()
                } catch (exception: MusicMapException) {
                    Log.w(TAG, "Music Map sync failed; pending events will retry on the next refresh", exception)
                }
            }
        }
    }
}
