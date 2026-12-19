package com.nhajc.android.ui.playlist

import androidx.annotation.StringRes
import com.nhajc.android.R
import com.nhajc.android.data.model.PlaylistError

@StringRes
fun PlaylistError.message(): Int = when (this) {
    PlaylistError.INVALID_INPUT -> R.string.error_invalid_input
    PlaylistError.INVALID_IMAGE -> R.string.error_invalid_image
    PlaylistError.LIMIT_REACHED -> R.string.error_playlist_limit
    PlaylistError.FULL -> R.string.error_playlist_full
    PlaylistError.SONGS_UNAVAILABLE -> R.string.error_playlist_songs_unavailable
    PlaylistError.CONFLICT -> R.string.playlist_changed
    PlaylistError.FORBIDDEN -> R.string.error_forbidden
    PlaylistError.NOT_FOUND -> R.string.error_not_found
    PlaylistError.SESSION_ENDED -> R.string.error_session_ended
    PlaylistError.NETWORK -> R.string.error_network
    PlaylistError.INVALID_RESPONSE -> R.string.error_invalid_response
    PlaylistError.SERVER -> R.string.error_server
}
