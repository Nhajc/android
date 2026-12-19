package com.nhajc.android.data.model

import kotlin.uuid.Uuid

data class Comment(
    val id: Uuid,
    val content: String,
    val time: String,
    val user: UserSummary,
    val replyCount: Int,
    val parentId: Uuid? = null
)

enum class CommentError {
    INVALID_INPUT,
    FORBIDDEN,
    NOT_FOUND,
    SESSION_ENDED,
    NETWORK,
    INVALID_RESPONSE,
    SERVER
}

class CommentException(val error: CommentError, cause: Throwable? = null) : Exception(error.name, cause)
