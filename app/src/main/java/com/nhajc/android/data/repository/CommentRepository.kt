package com.nhajc.android.data.repository

import com.nhajc.android.data.model.AppError
import com.nhajc.android.data.model.AppException
import com.nhajc.android.data.model.CommentItem
import com.nhajc.android.data.model.UserSummary
import com.nhajc.android.data.network.CommentApi
import com.nhajc.android.data.network.model.CommentRequest
import com.nhajc.android.data.network.model.CommentResponse
import com.nhajc.android.data.network.networkCall
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.uuid.Uuid

data class CommentPage(val items: List<CommentItem>, val page: Int, val hasNext: Boolean)

@Singleton
class CommentRepository @Inject constructor(private val api: CommentApi) {
    suspend fun comments(song: Uuid, page: Int) = networkCall {
        val result = api.getComments(song, page, 10)
        CommentPage(result.content.map { it.model() }, page, result.hasNext)
    }

    suspend fun replies(parent: Uuid, page: Int) = networkCall {
        val result = api.getReplies(parent, page, 10)
        CommentPage(result.content.map { it.model(parent) }, page, result.hasNext)
    }

    suspend fun post(song: Uuid, parent: Uuid?, text: String): CommentItem = networkCall {
        val content = text.trim()
        if (content.length !in 1..2000) throw AppException(AppError.INVALID_INPUT)
        val result = if (parent == null) {
            api.createComment(song, CommentRequest(content))
        } else {
            api.createReply(parent, CommentRequest(content))
        }
        result.model(parent)
    }

    suspend fun delete(id: Uuid) = networkCall { api.deleteComment(id) }
}

private fun CommentResponse.model(parent: Uuid? = null) = CommentItem(
    id,
    content,
    commentedAt.toString(),
    UserSummary(user.id, user.username, user.avatarUrl),
    replyCount,
    parent
)
