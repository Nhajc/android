package com.nhajc.android.data.model

import kotlin.uuid.Uuid

data class SessionTokens(
    val accessToken: String,
    val refreshToken: String,
    val sessionId: String = Uuid.random().toString()
) {
    override fun toString(): String = "SessionTokens(redacted)"
}
