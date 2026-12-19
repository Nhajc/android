package com.nhajc.android.ui.musicmap

import androidx.annotation.StringRes
import com.nhajc.android.R
import com.nhajc.android.data.model.MusicMapError

@StringRes
fun MusicMapError.message(): Int = when (this) {
    MusicMapError.INVALID_INPUT -> R.string.error_invalid_input
    MusicMapError.FORBIDDEN -> R.string.error_forbidden
    MusicMapError.NOT_FOUND -> R.string.error_not_found
    MusicMapError.CONFLICT -> R.string.music_map_conflict
    MusicMapError.SESSION_ENDED -> R.string.error_session_ended
    MusicMapError.NETWORK -> R.string.error_network
    MusicMapError.INVALID_RESPONSE -> R.string.error_invalid_response
    MusicMapError.SERVER -> R.string.error_server
}
