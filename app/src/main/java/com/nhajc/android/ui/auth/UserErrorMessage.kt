package com.nhajc.android.ui.auth

import androidx.annotation.StringRes
import com.nhajc.android.R
import com.nhajc.android.data.model.UserError

@StringRes
fun UserError.message(): Int = when (this) {
    UserError.INVALID_CREDENTIALS -> R.string.error_invalid_credentials
    UserError.USER_EXISTS -> R.string.error_user_exists
    UserError.INVALID_INPUT -> R.string.error_invalid_input
    UserError.INVALID_IMAGE -> R.string.error_invalid_image
    UserError.SESSION_ENDED -> R.string.error_session_ended
    UserError.NETWORK -> R.string.error_network
    UserError.INVALID_RESPONSE -> R.string.error_invalid_response
    UserError.SERVER -> R.string.error_server
}
