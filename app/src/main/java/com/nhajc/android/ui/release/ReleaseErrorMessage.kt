package com.nhajc.android.ui.release

import androidx.annotation.StringRes
import com.nhajc.android.R
import com.nhajc.android.data.model.ReleaseError

@StringRes
fun ReleaseError.message(): Int = when (this) {
    ReleaseError.NOT_FOUND -> R.string.error_not_found
    ReleaseError.SESSION_ENDED -> R.string.error_session_ended
    ReleaseError.NETWORK -> R.string.error_network
    ReleaseError.INVALID_RESPONSE -> R.string.error_invalid_response
    ReleaseError.SERVER -> R.string.error_server
}
