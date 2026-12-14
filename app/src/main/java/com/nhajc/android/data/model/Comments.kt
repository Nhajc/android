package com.nhajc.android.data.model

import kotlin.uuid.Uuid

data class CommentItem(
    val id: Uuid,
    val content: String,
    val time: String,
    val user: UserSummary,
    val replyCount: Int,
    val parentId: Uuid? = null,
    val replies: List<CommentItem> = emptyList(),
    val repliesLoaded: Boolean = false,
    val replyPage: Int = -1,
    val hasMoreReplies: Boolean = false,
    val loadingReplies: Boolean = false
)

data class CommentsState(
    val songId: Uuid? = null,
    val actorId: Uuid? = null,
    val isAdmin: Boolean = false,
    val items: List<CommentItem> = emptyList(),
    val page: Int = -1,
    val hasNext: Boolean = false,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val draft: String = "",
    val replyTo: CommentItem? = null,
    val deletion: CommentItem? = null,
    val error: AppError? = null
)
