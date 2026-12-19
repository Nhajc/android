package com.nhajc.android.ui.library

import androidx.annotation.StringRes
import com.nhajc.android.R
import com.nhajc.android.data.model.LibraryError

@StringRes
fun LibraryError.message(): Int = when (this) {
    LibraryError.INVALID_INPUT -> R.string.error_invalid_input
    LibraryError.SESSION_ENDED -> R.string.error_session_ended
    LibraryError.NETWORK -> R.string.error_network
    LibraryError.INVALID_RESPONSE -> R.string.error_invalid_response
    LibraryError.SERVER -> R.string.error_server
}
