package com.nhajc.android.data.model

import kotlin.uuid.Uuid

data class User(val id: Uuid, val username: String, val email: String, val role: UserRole, val avatarUrl: String?)

data class UserSummary(val id: Uuid, val username: String, val avatarUrl: String?)

enum class UserRole { USER, ADMIN }

enum class UserError {
    INVALID_CREDENTIALS,
    USER_EXISTS,
    INVALID_INPUT,
    INVALID_IMAGE,
    SESSION_ENDED,
    NETWORK,
    INVALID_RESPONSE,
    SERVER
}

class UserException(val error: UserError, cause: Throwable? = null) : Exception(error.name, cause)
