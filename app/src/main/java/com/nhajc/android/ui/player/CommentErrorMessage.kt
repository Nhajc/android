package com.nhajc.android.ui.player

import androidx.annotation.StringRes
import com.nhajc.android.R
import com.nhajc.android.data.model.CommentError

@StringRes
fun CommentError.message(): Int = when (this) {
    CommentError.INVALID_INPUT -> R.string.error_invalid_input
    CommentError.FORBIDDEN -> R.string.error_forbidden
    CommentError.NOT_FOUND -> R.string.error_not_found
    CommentError.SESSION_ENDED -> R.string.error_session_ended
    CommentError.NETWORK -> R.string.error_network
    CommentError.INVALID_RESPONSE -> R.string.error_invalid_response
    CommentError.SERVER -> R.string.error_server
}
