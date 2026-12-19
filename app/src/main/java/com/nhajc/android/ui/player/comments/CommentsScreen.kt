package com.nhajc.android.ui.player.comments

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.nhajc.android.R
import com.nhajc.android.data.model.Comment
import com.nhajc.android.data.model.CommentError
import com.nhajc.android.data.model.UserSummary
import com.nhajc.android.ui.common.CoverImage
import com.nhajc.android.ui.theme.NhajcTheme
import kotlin.uuid.Uuid

@Composable
fun CommentsScreen(player: Player, viewModel: CommentsViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    DisposableEffect(player) {
        viewModel.bindSong(player.currentMediaItem?.mediaId)
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                viewModel.bindSong(mediaItem?.mediaId)
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    CommentsScreen(
        uiState = uiState,
        onDraftChange = viewModel::draft,
        onSend = viewModel::send,
        onRetry = viewModel::retry,
        onReplyTo = viewModel::reply,
        onDeleteRequest = viewModel::askDelete,
        onDelete = viewModel::delete,
        onRepliesLoad = viewModel::replies,
        onLoadMore = viewModel::load
    )
}

@Composable
private fun CommentsScreen(
    uiState: CommentsUiState,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onRetry: () -> Unit,
    onReplyTo: (Comment?) -> Unit,
    onDeleteRequest: (Comment?) -> Unit,
    onDelete: () -> Unit,
    onRepliesLoad: (Uuid) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (uiState.songId == null) {
            item { Text(stringResource(R.string.comments_unknown_song)) }
        } else {
            item {
                uiState.replyTo?.let { parent ->
                    TextButton(enabled = !uiState.busy, onClick = { onReplyTo(null) }) {
                        Text(stringResource(R.string.comments_reply_to, parent.user.username) + " ×")
                    }
                }
                OutlinedTextField(
                    uiState.draft,
                    onDraftChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = if (uiState.replyTo == null) {
                        { Text(stringResource(R.string.comments_write)) }
                    } else {
                        null
                    },
                    label = if (uiState.replyTo != null) {
                        { Text(stringResource(R.string.comments_write_reply)) }
                    } else {
                        null
                    },
                    enabled = !uiState.busy,
                    isError = uiState.draft.length > 2000
                )
                TextButton(
                    enabled = !uiState.busy && uiState.draft.trim().length in 1..2000,
                    onClick = onSend
                ) { Text(stringResource(R.string.comments_send)) }
            }
            uiState.error?.let { error ->
                item {
                    Text(stringResource(error.message()), color = MaterialTheme.colorScheme.error)
                    TextButton(enabled = !uiState.loading && !uiState.busy, onClick = onRetry) {
                        Text(stringResource(R.string.try_again))
                    }
                }
            }
            if (uiState.items.isEmpty() && !uiState.loading) item { Text(stringResource(R.string.comments_empty)) }
            items(uiState.items, key = { it.comment.id.toString() }) { thread ->
                val comment = thread.comment
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        CommentContent(comment)
                        Row {
                            if (comment.replyCount > 0 && !thread.repliesLoaded) {
                                TextButton(
                                    enabled = !thread.loadingReplies,
                                    onClick = { onRepliesLoad(comment.id) }
                                ) {
                                    Text(stringResource(R.string.comments_replies))
                                }
                            }
                            TextButton(enabled = !uiState.busy, onClick = { onReplyTo(comment) }) {
                                Text(stringResource(R.string.comments_reply))
                            }
                            if (uiState.actorId == comment.user.id || uiState.isAdmin) {
                                DeleteCommentButton(!uiState.busy) { onDeleteRequest(comment) }
                            }
                        }
                        thread.replies.forEach { reply ->
                            Column(Modifier.padding(start = 20.dp, top = 8.dp)) {
                                CommentContent(reply) {
                                    if (uiState.actorId == reply.user.id || uiState.isAdmin) {
                                        DeleteCommentButton(!uiState.busy) { onDeleteRequest(reply) }
                                    }
                                }
                            }
                        }
                        if (thread.hasMoreReplies) {
                            TextButton(
                                enabled = !thread.loadingReplies,
                                onClick = {
                                    onRepliesLoad(comment.id)
                                }
                            ) { Text(stringResource(R.string.search_load_more)) }
                        }
                        if (thread.loadingReplies) LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            }
            if (uiState.loading) item { CircularProgressIndicator() }
            if (uiState.hasNext) {
                item {
                    TextButton(enabled = !uiState.loading, onClick = onLoadMore) {
                        Text(stringResource(R.string.search_load_more))
                    }
                }
            }
        }
    }
    uiState.deletion?.let { comment ->
        AlertDialog(
            onDismissRequest = { if (!uiState.busy) onDeleteRequest(null) },
            title = { Text(stringResource(R.string.manage_delete)) },
            text = {
                Column {
                    Text(comment.content)
                    uiState.error?.let {
                        Text(stringResource(it.message()), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !uiState.busy, onClick = onDelete) {
                    Text(stringResource(R.string.manage_delete))
                }
            },
            dismissButton = {
                TextButton(enabled = !uiState.busy, onClick = { onDeleteRequest(null) }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun CommentContent(item: Comment, trailingContent: @Composable () -> Unit = {}) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CoverImage(item.user.avatarUrl, Icons.Outlined.Person, Modifier.size(32.dp))
        Column(Modifier.weight(1f)) {
            Text(item.user.username, style = MaterialTheme.typography.titleSmall)
            Text(item.time.replace('T', ' ').take(16) + " UTC", style = MaterialTheme.typography.labelSmall)
            Text(item.content)
        }
        trailingContent()
    }
}

@Composable
private fun DeleteCommentButton(enabled: Boolean, onDelete: () -> Unit) {
    TextButton(enabled = enabled, onClick = onDelete) {
        Text(stringResource(R.string.manage_delete))
    }
}

@StringRes
private fun CommentError.message(): Int = when (this) {
    CommentError.INVALID_INPUT -> R.string.error_invalid_input
    CommentError.FORBIDDEN -> R.string.error_forbidden
    CommentError.NOT_FOUND -> R.string.error_not_found
    CommentError.SESSION_ENDED -> R.string.error_session_ended
    CommentError.NETWORK -> R.string.error_network
    CommentError.INVALID_RESPONSE -> R.string.error_invalid_response
    CommentError.SERVER -> R.string.error_server
}

@Preview(name = "Comments Light", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Comments Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CommentsScreenPreview() {
    val listener = UserSummary(Uuid.random(), "listener", null)
    val comment = Comment(
        id = Uuid.random(),
        content = "This chorus never gets old.",
        time = "2026-12-19T10:00:00Z",
        user = listener,
        replyCount = 1
    )
    val reply = Comment(
        id = Uuid.random(),
        content = "Agreed!",
        time = "2026-12-19T10:05:00Z",
        user = listener,
        replyCount = 0,
        parentId = comment.id
    )

    NhajcTheme(darkTheme = isSystemInDarkTheme()) {
        CommentsScreen(
            uiState = CommentsUiState(
                songId = Uuid.random(),
                actorId = listener.id,
                items = listOf(CommentThread(comment, replies = listOf(reply), repliesLoaded = true))
            ),
            onDraftChange = {},
            onSend = {},
            onRetry = {},
            onReplyTo = {},
            onDeleteRequest = {},
            onDelete = {},
            onRepliesLoad = {},
            onLoadMore = {}
        )
    }
}
