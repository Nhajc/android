package com.nhajc.android.ui.downloads

import android.content.Context
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nhajc.android.R
import com.nhajc.android.data.model.AppError
import com.nhajc.android.data.model.AppException
import com.nhajc.android.data.model.Song
import com.nhajc.android.data.repository.DownloadRepository
import com.nhajc.android.ui.common.message
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@HiltViewModel
class OfflineActionsViewModel @Inject constructor(
    private val downloads: DownloadRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {
    val items = downloads.items

    fun enqueue(songs: List<Song>) = action {
        downloads.enqueue(songs)
        Toast.makeText(context, R.string.offline_queued, Toast.LENGTH_SHORT).show()
    }

    fun retry(id: String) = action { downloads.retry(id) }

    fun remove(id: String) = action { downloads.remove(id) }

    private fun action(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("OfflineActions", "Download action failed", error)
                val message = (error as? AppException)?.error ?: AppError.SERVER
                Toast.makeText(context, message.message(), Toast.LENGTH_LONG).show()
            }
        }
    }
}
