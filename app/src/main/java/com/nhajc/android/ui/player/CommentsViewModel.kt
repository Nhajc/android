package com.nhajc.android.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nhajc.android.data.model.AppError
import com.nhajc.android.data.model.AppException
import com.nhajc.android.data.model.CommentItem
import com.nhajc.android.data.model.CommentsState
import com.nhajc.android.data.model.UserRole
import com.nhajc.android.data.repository.CommentRepository
import com.nhajc.android.data.repository.UserRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class CommentsViewModel @Inject constructor(private val repository: CommentRepository, users: UserRepository) :
    ViewModel() {
    private val mutable = MutableStateFlow(CommentsState())
    val state = mutable.asStateFlow()
    private var loading: Job? = null
    private var posting: Job? = null
    private var retryAction: (() -> Unit)? = null

    init {
        viewModelScope.launch {
            users.user.collect { user ->
                mutable.update { it.copy(actorId = user?.id, isAdmin = user?.role == UserRole.ADMIN) }
            }
        }
    }

    fun bindSong(value: String?) {
        val id = value?.let(Uuid::parseOrNull)
        if (state.value.songId == id) return
        loading?.cancel()
        posting?.cancel()
        retryAction = null
        val current = state.value
        mutable.value = CommentsState(songId = id, actorId = current.actorId, isAdmin = current.isAdmin)
        load()
    }

    fun draft(value: String) {
        mutable.update { it.copy(draft = value, error = null) }
    }

    fun retry() {
        if (!state.value.busy) (retryAction ?: ::load).invoke()
    }

    fun reply(item: CommentItem?) {
        if (!state.value.busy) mutable.update { it.copy(replyTo = item, error = null) }
    }

    fun askDelete(item: CommentItem?) {
        if (!state.value.busy) mutable.update { it.copy(deletion = item, error = null) }
    }

    fun load() {
        val snapshot = state.value
        val id = snapshot.songId ?: return
        if (snapshot.loading || (snapshot.page >= 0 && !snapshot.hasNext)) return
        mutable.update { it.copy(loading = true, error = null) }
        loading = viewModelScope.launch {
            try {
                val result = repository.comments(id, snapshot.page + 1)
                if (state.value.songId ==
                    id
                ) {
                    mutable.update {
                        it.copy(
                            items = (it.items + result.items).distinctBy { c -> c.id },
                            page = result.page,
                            hasNext = result.hasNext
                        )
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (state.value.songId ==
                    id
                ) {
                    retryAction = ::load
                    mutable.update { it.copy(error = error.appError()) }
                }
            } finally {
                if (state.value.songId == id) mutable.update { it.copy(loading = false) }
            }
        }
    }

    fun replies(id: Uuid) {
        val snapshot = state.value
        val parent = snapshot.items.firstOrNull { it.id == id } ?: return
        if (parent.loadingReplies || (parent.repliesLoaded && !parent.hasMoreReplies)) return
        edit(id) { it.copy(loadingReplies = true) }
        viewModelScope.launch {
            try {
                val result = repository.replies(id, parent.replyPage + 1)
                if (state.value.songId ==
                    snapshot.songId
                ) {
                    edit(id) {
                        it.copy(
                            replies = (it.replies + result.items).distinctBy { r -> r.id }
                                .sortedWith(
                                    compareBy<CommentItem> { r ->
                                        kotlin.time.Instant.parse(r.time)
                                    }.thenBy { r -> r.id.toString() }
                                ),
                            replyPage = result.page,
                            hasMoreReplies = result.hasNext,
                            repliesLoaded = true
                        )
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (state.value.songId ==
                    snapshot.songId
                ) {
                    retryAction = { replies(id) }
                    mutable.update { it.copy(error = error.appError()) }
                }
            } finally {
                if (state.value.songId == snapshot.songId) edit(id) { it.copy(loadingReplies = false) }
            }
        }
    }

    fun send() {
        val snapshot = state.value
        val id = snapshot.songId ?: return
        if (snapshot.busy || snapshot.draft.trim().length !in 1..2000) return
        mutable.update { it.copy(busy = true, error = null) }
        posting = viewModelScope.launch {
            try {
                val result = repository.post(id, snapshot.replyTo?.id, snapshot.draft)
                if (state.value.songId != id) return@launch
                if (result.parentId == null) {
                    mutable.update { it.copy(items = listOf(result) + it.items) }
                } else {
                    edit(result.parentId) {
                        it.copy(
                            replyCount = it.replyCount + 1,
                            replies = it.replies + result
                        )
                    }
                }
                mutable.update { it.copy(draft = "", replyTo = null) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (state.value.songId ==
                    id
                ) {
                    retryAction = ::send
                    mutable.update { it.copy(error = error.appError()) }
                }
            } finally {
                if (state.value.songId == id) mutable.update { it.copy(busy = false) }
            }
        }
    }

    fun delete() {
        val snapshot = state.value
        val item = snapshot.deletion ?: return
        if (snapshot.busy) return
        mutable.update { it.copy(busy = true, error = null) }
        posting = viewModelScope.launch {
            try {
                repository.delete(item.id)
                if (state.value.songId != snapshot.songId) return@launch
                if (item.parentId == null) {
                    mutable.update {
                        it.copy(
                            items = it.items.filterNot { c -> c.id == item.id },
                            replyTo = it.replyTo?.takeUnless { c -> c.id == item.id }
                        )
                    }
                } else {
                    edit(item.parentId) {
                        it.copy(
                            replies = it.replies.filterNot { r -> r.id == item.id },
                            replyCount = (
                                it.replyCount -
                                    1
                                ).coerceAtLeast(0)
                        )
                    }
                }
                mutable.update { it.copy(deletion = null) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (state.value.songId ==
                    snapshot.songId
                ) {
                    retryAction = ::delete
                    mutable.update { it.copy(error = error.appError()) }
                }
            } finally {
                if (state.value.songId == snapshot.songId) mutable.update { it.copy(busy = false) }
            }
        }
    }

    private fun edit(id: Uuid, change: (CommentItem) -> CommentItem) {
        mutable.update { it.copy(items = it.items.map { item -> if (item.id == id) change(item) else item }) }
    }
}

private fun Exception.appError() = (this as? AppException)?.error ?: AppError.SERVER
