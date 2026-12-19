package com.nhajc.android.data.repository

import com.nhajc.android.data.model.Comment
import com.nhajc.android.data.model.CommentError
import com.nhajc.android.data.model.CommentException
import com.nhajc.android.data.model.Slice
import com.nhajc.android.data.network.CommentApi
import com.nhajc.android.data.network.model.CommentRequest
import com.nhajc.android.data.network.model.CommentResponse
import com.nhajc.android.data.network.networkCall
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.uuid.Uuid

@Singleton
class CommentRepository @Inject constructor(private val api: CommentApi) {
    suspend fun comments(song: Uuid, page: Int) = call {
        val result = api.getComments(song, page, 10)
        Slice(result.content.map { it.model() }, result.hasNext)
    }

    suspend fun replies(parent: Uuid, page: Int) = call {
        val result = api.getReplies(parent, page, 10)
        Slice(result.content.map { it.model(parent) }, result.hasNext)
    }

    suspend fun post(song: Uuid, parent: Uuid?, text: String): Comment = call {
        val content = text.trim()
        if (content.length !in 1..2000) throw CommentException(CommentError.INVALID_INPUT)
        val result = if (parent == null) {
            api.createComment(song, CommentRequest(content))
        } else {
            api.createReply(parent, CommentRequest(content))
        }
        result.model(parent)
    }

    suspend fun delete(id: Uuid) = call { api.deleteComment(id) }

    private suspend fun <T> call(block: suspend () -> T): T = networkCall(
        httpError = { error ->
            CommentException(
                when (error.code()) {
                    400 -> CommentError.INVALID_INPUT
                    401 -> CommentError.SESSION_ENDED
                    403 -> CommentError.FORBIDDEN
                    404 -> CommentError.NOT_FOUND
                    else -> CommentError.SERVER
                },
                error
            )
        },
        networkError = { CommentException(CommentError.NETWORK, it) },
        serializationError = { CommentException(CommentError.INVALID_RESPONSE, it) },
        block = block
    )
}

private fun CommentResponse.model(parent: Uuid? = null) = Comment(
    id,
    content,
    commentedAt.toString(),
    user.asModel(),
    replyCount,
    parent
)
