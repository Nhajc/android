package com.nhajc.android.ui.player.comments

import com.nhajc.android.data.model.Comment
import com.nhajc.android.data.model.CommentError
import kotlin.uuid.Uuid

data class CommentThread(
    val comment: Comment,
    val replies: List<Comment> = emptyList(),
    val repliesLoaded: Boolean = false,
    val replyPage: Int = -1,
    val hasMoreReplies: Boolean = false,
    val loadingReplies: Boolean = false
)

data class CommentsUiState(
    val songId: Uuid? = null,
    val actorId: Uuid? = null,
    val isAdmin: Boolean = false,
    val items: List<CommentThread> = emptyList(),
    val page: Int = -1,
    val hasNext: Boolean = false,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val draft: String = "",
    val replyTo: Comment? = null,
    val deletion: Comment? = null,
    val error: CommentError? = null
)
