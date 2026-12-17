package com.nhajc.android.ui.player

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
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.nhajc.android.R
import com.nhajc.android.data.model.CommentItem
import com.nhajc.android.ui.common.CoverImage
import com.nhajc.android.ui.common.message

@Composable
internal fun CommentsRoute(player: Player, viewModel: CommentsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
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
    LazyColumn(
        Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.songId == null) {
            item { Text(stringResource(R.string.comments_unknown_song)) }
        } else {
            item {
                state.replyTo?.let { parent ->
                    TextButton(enabled = !state.busy, onClick = { viewModel.reply(null) }) {
                        Text(stringResource(R.string.comments_reply_to, parent.user.username) + " ×")
                    }
                }
                OutlinedTextField(
                    state.draft,
                    viewModel::draft,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = if (state.replyTo == null) {
                        { Text(stringResource(R.string.comments_write)) }
                    } else {
                        null
                    },
                    label = if (state.replyTo != null) {
                        { Text(stringResource(R.string.comments_write_reply)) }
                    } else {
                        null
                    },
                    enabled = !state.busy,
                    isError = state.draft.length > 2000
                )
                TextButton(
                    enabled = !state.busy && state.draft.trim().length in 1..2000,
                    onClick = viewModel::send
                ) { Text(stringResource(R.string.comments_send)) }
            }
            state.error?.let { error ->
                item {
                    Text(stringResource(error.message()), color = MaterialTheme.colorScheme.error)
                    TextButton(enabled = !state.loading && !state.busy, onClick = viewModel::retry) {
                        Text(stringResource(R.string.try_again))
                    }
                }
            }
            if (state.items.isEmpty() && !state.loading) item { Text(stringResource(R.string.comments_empty)) }
            items(state.items, key = { it.id.toString() }) { comment ->
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        CommentContent(comment)
                        Row {
                            if (comment.replyCount > 0 && !comment.repliesLoaded) {
                                TextButton(
                                    enabled = !comment.loadingReplies,
                                    onClick = { viewModel.replies(comment.id) }
                                ) {
                                    Text(stringResource(R.string.comments_replies))
                                }
                            }
                            TextButton(enabled = !state.busy, onClick = { viewModel.reply(comment) }) {
                                Text(stringResource(R.string.comments_reply))
                            }
                            if (state.actorId == comment.user.id || state.isAdmin) {
                                DeleteCommentButton(!state.busy) { viewModel.askDelete(comment) }
                            }
                        }
                        comment.replies.forEach { reply ->
                            Column(Modifier.padding(start = 20.dp, top = 8.dp)) {
                                CommentContent(reply) {
                                    if (state.actorId == reply.user.id || state.isAdmin) {
                                        DeleteCommentButton(!state.busy) { viewModel.askDelete(reply) }
                                    }
                                }
                            }
                        }
                        if (comment.hasMoreReplies) {
                            TextButton(
                                enabled = !comment.loadingReplies,
                                onClick = {
                                    viewModel.replies(comment.id)
                                }
                            ) { Text(stringResource(R.string.search_load_more)) }
                        }
                        if (comment.loadingReplies) LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            }
            if (state.loading) item { CircularProgressIndicator() }
            if (state.hasNext) {
                item {
                    TextButton(enabled = !state.loading, onClick = viewModel::load) {
                        Text(stringResource(R.string.search_load_more))
                    }
                }
            }
        }
    }
    state.deletion?.let { comment ->
        AlertDialog(
            onDismissRequest = { if (!state.busy) viewModel.askDelete(null) },
            title = { Text(stringResource(R.string.manage_delete)) },
            text = {
                Column {
                    Text(comment.content)
                    state.error?.let {
                        Text(stringResource(it.message()), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !state.busy, onClick = viewModel::delete) {
                    Text(stringResource(R.string.manage_delete))
                }
            },
            dismissButton = {
                TextButton(enabled = !state.busy, onClick = { viewModel.askDelete(null) }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun CommentContent(item: CommentItem, trailingContent: @Composable () -> Unit = {}) {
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
