package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ForumConstants
import com.example.data.model.ForumPost
import com.example.data.model.ForumQuoteHelper
import com.example.data.model.ForumReply
import com.example.data.model.ForumReport
import com.example.data.model.ForumResult
import com.example.data.model.QuoteTarget
import com.example.data.remote.ForumRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed class ForumUiState<out T> {
    data object Loading : ForumUiState<Nothing>()
    data class Success<T>(val data: T) : ForumUiState<T>()
    data class Error(val message: String) : ForumUiState<Nothing>()
}

data class ReplyTargetPost(
    val postId: String,
    val quote: QuoteTarget
)

class ForumViewModel(
    private val repository: ForumRepository = ForumRepository()
) : ViewModel() {

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _postsState = MutableStateFlow<ForumUiState<List<ForumPost>>>(ForumUiState.Loading)
    val postsState: StateFlow<ForumUiState<List<ForumPost>>> = _postsState.asStateFlow()

    private val _selectedCategory = MutableStateFlow("All")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _selectedPost = MutableStateFlow<ForumPost?>(null)
    val selectedPost: StateFlow<ForumPost?> = _selectedPost.asStateFlow()

    private val _repliesState = MutableStateFlow<ForumUiState<List<ForumReply>>>(ForumUiState.Loading)
    val repliesState: StateFlow<ForumUiState<List<ForumReply>>> = _repliesState.asStateFlow()

    private val _reportsState = MutableStateFlow<ForumUiState<List<ForumReport>>>(ForumUiState.Loading)
    val reportsState: StateFlow<ForumUiState<List<ForumReport>>> = _reportsState.asStateFlow()

    private val _activeQuote = MutableStateFlow<QuoteTarget?>(null)
    val activeQuote: StateFlow<QuoteTarget?> = _activeQuote.asStateFlow()

    private val _activeReplyPost = MutableStateFlow<ReplyTargetPost?>(null)
    val activeReplyPost: StateFlow<ReplyTargetPost?> = _activeReplyPost.asStateFlow()

    private val _inlineReplies = MutableStateFlow<Map<String, List<ForumReply>>>(emptyMap())
    val inlineReplies: StateFlow<Map<String, List<ForumReply>>> = _inlineReplies.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _avatarUrls = MutableStateFlow<Map<String, String>>(emptyMap())
    val avatarUrls: StateFlow<Map<String, String>> = _avatarUrls.asStateFlow()

    private var cachedUserId: String = ""
    private var cachedToken: String? = null

    fun clearToast() {
        _toastMessage.value = null
    }

    fun initialize(userId: String, accessToken: String?) {
        cachedUserId = userId
        cachedToken = accessToken
        viewModelScope.launch {
            when (val adminRes = repository.checkIsAdmin(userId, accessToken)) {
                is ForumResult.Success -> _isAdmin.value = adminRes.data
                is ForumResult.Error -> _isAdmin.value = false
            }
        }
        loadPosts()
    }

    fun selectCategory(category: String) {
        _selectedCategory.value = category
        loadPosts()
    }

    fun loadPosts() {
        val uid = cachedUserId
        val token = cachedToken
        if (uid.isBlank() && token.isNullOrBlank()) {
            _postsState.value = ForumUiState.Error("Please sign in to access the Community Forum.")
            return
        }
        _postsState.value = ForumUiState.Loading
        viewModelScope.launch {
            when (val res = repository.fetchPosts(uid, token, _selectedCategory.value)) {
                is ForumResult.Success -> {
                    _postsState.value = ForumUiState.Success(res.data)
                    val currentOpen = _selectedPost.value
                    if (currentOpen != null) {
                        res.data.find { it.id == currentOpen.id }?.let { updated ->
                            _selectedPost.value = updated
                        }
                    }
                    resolveAvatars(res.data.map { it.userId })
                }
                is ForumResult.Error -> _postsState.value = ForumUiState.Error(res.message)
            }
        }
    }

    private fun resolveAvatars(userIds: Collection<String>) {
        val missing = userIds.filter { it.isNotBlank() && !_avatarUrls.value.containsKey(it) }.distinct()
        if (missing.isEmpty()) return
        viewModelScope.launch {
            val found = repository.fetchProfileAvatars(missing, cachedToken)
            if (found.isNotEmpty()) {
                _avatarUrls.value = _avatarUrls.value + found
            }
        }
    }

    fun openPost(post: ForumPost) {
        _selectedPost.value = post
        _activeQuote.value = null
        loadReplies(post.id)
    }

    fun closePost() {
        _selectedPost.value = null
        _activeQuote.value = null
    }

    fun loadReplies(postId: String) {
        _repliesState.value = ForumUiState.Loading
        viewModelScope.launch {
            when (val res = repository.fetchReplies(postId, cachedToken)) {
                is ForumResult.Success -> {
                    _repliesState.value = ForumUiState.Success(res.data)
                    resolveAvatars(res.data.map { it.userId })
                }
                is ForumResult.Error -> _repliesState.value = ForumUiState.Error(res.message)
            }
        }
    }

    fun setQuoteTarget(target: QuoteTarget?) {
        _activeQuote.value = target
    }

    fun setInlineReplyTarget(
        postId: String,
        authorName: String,
        rawBody: String
    ) {
        _activeReplyPost.value = ReplyTargetPost(
            postId = postId,
            quote = ForumQuoteHelper.buildQuoteTarget(authorName, rawBody)
        )
    }

    fun clearInlineReplyTarget() {
        _activeReplyPost.value = null
    }

    fun sendQuickMessage(
        rawInput: String,
        onComplete: (Boolean, String?) -> Unit
    ) {
        val cleanBody = rawInput.trim()
        if (cleanBody.length < ForumConstants.BODY_MIN) {
            onComplete(false, "Write at least ${ForumConstants.BODY_MIN} characters, or press and hold a chat to reply.")
            return
        }
        if (cleanBody.length > ForumConstants.BODY_MAX) {
            onComplete(false, "Message cannot exceed ${ForumConstants.BODY_MAX} characters.")
            return
        }
        val targetCategory = when {
            _selectedCategory.value == "All" -> ForumConstants.CATEGORY_GENERAL
            _selectedCategory.value == ForumConstants.CATEGORY_ANNOUNCEMENTS && !_isAdmin.value ->
                ForumConstants.CATEGORY_GENERAL
            else -> _selectedCategory.value
        }
        val firstLine = cleanBody.lineSequence().firstOrNull()?.trim().orEmpty().ifBlank { cleanBody }
        val derivedTitle = if (firstLine.length <= 60) {
            firstLine
        } else {
            firstLine.take(57).trimEnd() + "..."
        }
        val finalTitle = derivedTitle.take(ForumConstants.TITLE_MAX)

        _isSubmitting.value = true
        viewModelScope.launch {
            val res = repository.createPost(finalTitle, cleanBody, targetCategory, cachedUserId, cachedToken)
            _isSubmitting.value = false
            when (res) {
                is ForumResult.Success -> {
                    _toastMessage.value = "Message sent!"
                    loadPosts()
                    onComplete(true, null)
                }
                is ForumResult.Error -> onComplete(false, res.message)
            }
        }
    }

    fun sendInlineReply(
        postId: String,
        rawInput: String,
        onComplete: (Boolean, String?) -> Unit
    ) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            onComplete(false, "Write a reply before sending.")
            return
        }
        val quote = _activeReplyPost.value?.takeIf { it.postId == postId }?.quote
        val finalBody = ForumQuoteHelper.composeReplyBody(quote, trimmed)
        if (finalBody.length > ForumConstants.REPLY_MAX) {
            onComplete(false, "Reply cannot exceed ${ForumConstants.REPLY_MAX} characters including the quote.")
            return
        }
        _isSubmitting.value = true
        viewModelScope.launch {
            val res = repository.createReply(postId, finalBody, cachedUserId, cachedToken)
            _isSubmitting.value = false
            when (res) {
                is ForumResult.Success -> {
                    _activeReplyPost.value = null
                    val existing = _inlineReplies.value[postId].orEmpty()
                    _inlineReplies.value = _inlineReplies.value + (postId to (existing + res.data))
                    val posts = (_postsState.value as? ForumUiState.Success)?.data?.map {
                        if (it.id == postId) it.copy(repliesCount = it.repliesCount + 1) else it
                    }
                    if (posts != null) _postsState.value = ForumUiState.Success(posts)
                    if (_selectedPost.value?.id == postId) {
                        _selectedPost.value = _selectedPost.value?.copy(
                            repliesCount = (_selectedPost.value?.repliesCount ?: 0) + 1
                        )
                    }
                    resolveAvatars(listOf(res.data.userId))
                    _toastMessage.value = "Reply sent!"
                    onComplete(true, null)
                }
                is ForumResult.Error -> onComplete(false, res.message)
            }
        }
    }

    fun createPost(
        title: String,
        body: String,
        category: String,
        onComplete: (Boolean, String?) -> Unit
    ) {
        val cleanTitle = title.trim()
        val cleanBody = body.trim()
        when {
            cleanTitle.length !in ForumConstants.TITLE_MIN..ForumConstants.TITLE_MAX -> {
                onComplete(false, "Title must be between ${ForumConstants.TITLE_MIN} and ${ForumConstants.TITLE_MAX} characters.")
                return
            }
            cleanBody.length !in ForumConstants.BODY_MIN..ForumConstants.BODY_MAX -> {
                onComplete(false, "Message must be between ${ForumConstants.BODY_MIN} and ${ForumConstants.BODY_MAX} characters.")
                return
            }
            category == ForumConstants.CATEGORY_ANNOUNCEMENTS && !_isAdmin.value -> {
                onComplete(false, "Only admins can post in Announcements.")
                return
            }
        }
        _isSubmitting.value = true
        viewModelScope.launch {
            val res = repository.createPost(cleanTitle, cleanBody, category, cachedUserId, cachedToken)
            _isSubmitting.value = false
            when (res) {
                is ForumResult.Success -> {
                    _toastMessage.value = "Topic posted!"
                    loadPosts()
                    onComplete(true, null)
                }
                is ForumResult.Error -> onComplete(false, res.message)
            }
        }
    }

    fun updatePost(
        postId: String,
        title: String,
        body: String,
        category: String,
        onComplete: (Boolean, String?) -> Unit
    ) {
        val cleanTitle = title.trim()
        val cleanBody = body.trim()
        when {
            cleanTitle.length !in ForumConstants.TITLE_MIN..ForumConstants.TITLE_MAX -> {
                onComplete(false, "Title must be between ${ForumConstants.TITLE_MIN} and ${ForumConstants.TITLE_MAX} characters.")
                return
            }
            cleanBody.length !in ForumConstants.BODY_MIN..ForumConstants.BODY_MAX -> {
                onComplete(false, "Message must be between ${ForumConstants.BODY_MIN} and ${ForumConstants.BODY_MAX} characters.")
                return
            }
            category == ForumConstants.CATEGORY_ANNOUNCEMENTS && !_isAdmin.value -> {
                onComplete(false, "Only admins can use the Announcements category.")
                return
            }
        }
        _isSubmitting.value = true
        viewModelScope.launch {
            val res = repository.updatePost(postId, cleanTitle, cleanBody, category, cachedToken)
            _isSubmitting.value = false
            when (res) {
                is ForumResult.Success -> {
                    _toastMessage.value = "Topic updated."
                    val current = _selectedPost.value
                    if (current?.id == postId) {
                        _selectedPost.value = res.data.copy(
                            likesCount = current.likesCount,
                            repliesCount = current.repliesCount,
                            isLikedByMe = current.isLikedByMe
                        )
                    }
                    loadPosts()
                    onComplete(true, null)
                }
                is ForumResult.Error -> onComplete(false, res.message)
            }
        }
    }

    fun togglePin(post: ForumPost) {
        if (!_isAdmin.value) {
            _toastMessage.value = "Only admins can pin topics."
            return
        }
        viewModelScope.launch {
            when (val res = repository.setPostPinned(post.id, !post.isPinned, cachedToken)) {
                is ForumResult.Success -> {
                    _toastMessage.value = if (res.data) "Topic pinned." else "Topic unpinned."
                    if (_selectedPost.value?.id == post.id) {
                        _selectedPost.value = _selectedPost.value?.copy(isPinned = res.data)
                    }
                    loadPosts()
                }
                is ForumResult.Error -> _toastMessage.value = res.message
            }
        }
    }

    fun deletePost(postId: String, onDeleted: (() -> Unit)? = null) {
        viewModelScope.launch {
            when (val res = repository.deletePost(postId, cachedToken)) {
                is ForumResult.Success -> {
                    _toastMessage.value = "Topic deleted."
                    if (_selectedPost.value?.id == postId) {
                        _selectedPost.value = null
                    }
                    loadPosts()
                    onDeleted?.invoke()
                }
                is ForumResult.Error -> _toastMessage.value = res.message
            }
        }
    }

    fun toggleLike(post: ForumPost) {
        viewModelScope.launch {
            when (val res = repository.toggleLike(post.id, post.isLikedByMe, cachedUserId, cachedToken)) {
                is ForumResult.Success -> {
                    val nowLiked = res.data
                    val delta = when {
                        nowLiked && !post.isLikedByMe -> 1
                        !nowLiked && post.isLikedByMe -> -1
                        else -> 0
                    }
                    val newCount = (post.likesCount + delta).coerceAtLeast(0)
                    val updatedList = (_postsState.value as? ForumUiState.Success)?.data?.map {
                        if (it.id == post.id) it.copy(isLikedByMe = nowLiked, likesCount = newCount) else it
                    }
                    if (updatedList != null) {
                        _postsState.value = ForumUiState.Success(updatedList)
                    }
                    if (_selectedPost.value?.id == post.id) {
                        _selectedPost.value = _selectedPost.value?.copy(
                            isLikedByMe = nowLiked,
                            likesCount = newCount
                        )
                    }
                }
                is ForumResult.Error -> _toastMessage.value = res.message
            }
        }
    }

    fun sendReply(
        postId: String,
        rawInput: String,
        onComplete: (Boolean, String?) -> Unit
    ) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            onComplete(false, "Write a message before sending.")
            return
        }
        val finalBody = ForumQuoteHelper.composeReplyBody(_activeQuote.value, trimmed)
        if (finalBody.length > ForumConstants.REPLY_MAX) {
            onComplete(false, "Reply cannot exceed ${ForumConstants.REPLY_MAX} characters including the quote.")
            return
        }
        _isSubmitting.value = true
        viewModelScope.launch {
            val res = repository.createReply(postId, finalBody, cachedUserId, cachedToken)
            _isSubmitting.value = false
            when (res) {
                is ForumResult.Success -> {
                    _activeQuote.value = null
                    val currentReplies = (_repliesState.value as? ForumUiState.Success)?.data.orEmpty()
                    _repliesState.value = ForumUiState.Success(currentReplies + res.data)
                    if (_selectedPost.value?.id == postId) {
                        _selectedPost.value = _selectedPost.value?.copy(
                            repliesCount = (_selectedPost.value?.repliesCount ?: 0) + 1
                        )
                    }
                    val posts = (_postsState.value as? ForumUiState.Success)?.data?.map {
                        if (it.id == postId) it.copy(repliesCount = it.repliesCount + 1) else it
                    }
                    if (posts != null) _postsState.value = ForumUiState.Success(posts)
                    onComplete(true, null)
                }
                is ForumResult.Error -> onComplete(false, res.message)
            }
        }
    }

    fun updateReply(
        replyId: String,
        newBody: String,
        onComplete: (Boolean, String?) -> Unit
    ) {
        val trimmed = newBody.trim()
        if (trimmed.length !in ForumConstants.REPLY_MIN..ForumConstants.REPLY_MAX) {
            onComplete(false, "Reply must be between 1 and ${ForumConstants.REPLY_MAX} characters.")
            return
        }
        _isSubmitting.value = true
        viewModelScope.launch {
            val res = repository.updateReply(replyId, trimmed, cachedToken)
            _isSubmitting.value = false
            when (res) {
                is ForumResult.Success -> {
                    _toastMessage.value = "Reply updated."
                    val currentReplies = (_repliesState.value as? ForumUiState.Success)?.data?.map {
                        if (it.id == replyId) res.data else it
                    }
                    if (currentReplies != null) {
                        _repliesState.value = ForumUiState.Success(currentReplies)
                    }
                    onComplete(true, null)
                }
                is ForumResult.Error -> onComplete(false, res.message)
            }
        }
    }

    fun deleteReply(postId: String, replyId: String) {
        viewModelScope.launch {
            when (val res = repository.deleteReply(replyId, cachedToken)) {
                is ForumResult.Success -> {
                    _toastMessage.value = "Reply deleted."
                    val currentReplies = (_repliesState.value as? ForumUiState.Success)?.data
                        ?.filterNot { it.id == replyId }
                    if (currentReplies != null) {
                        _repliesState.value = ForumUiState.Success(currentReplies)
                    }
                    if (_selectedPost.value?.id == postId) {
                        _selectedPost.value = _selectedPost.value?.copy(
                            repliesCount = ((_selectedPost.value?.repliesCount ?: 1) - 1).coerceAtLeast(0)
                        )
                    }
                    loadPosts()
                }
                is ForumResult.Error -> _toastMessage.value = res.message
            }
        }
    }

    fun submitReport(
        targetType: String,
        targetId: String,
        reason: String,
        onComplete: (Boolean, String?) -> Unit
    ) {
        val cleanReason = reason.trim()
        if (cleanReason.length !in ForumConstants.REPORT_REASON_MIN..ForumConstants.REPORT_REASON_MAX) {
            onComplete(
                false,
                "Reason must be between ${ForumConstants.REPORT_REASON_MIN} and ${ForumConstants.REPORT_REASON_MAX} characters."
            )
            return
        }
        _isSubmitting.value = true
        viewModelScope.launch {
            val res = repository.submitReport(targetType, targetId, cleanReason, cachedUserId, cachedToken)
            _isSubmitting.value = false
            when (res) {
                is ForumResult.Success -> {
                    _toastMessage.value = "Report submitted for review."
                    onComplete(true, null)
                }
                is ForumResult.Error -> onComplete(false, res.message)
            }
        }
    }

    fun loadReports() {
        if (!_isAdmin.value) {
            _reportsState.value = ForumUiState.Error("Admin access required.")
            return
        }
        _reportsState.value = ForumUiState.Loading
        viewModelScope.launch {
            when (val res = repository.fetchReports(cachedToken)) {
                is ForumResult.Success -> _reportsState.value = ForumUiState.Success(res.data)
                is ForumResult.Error -> _reportsState.value = ForumUiState.Error(res.message)
            }
        }
    }

    fun updateReportStatus(reportId: String, status: String) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            when (val res = repository.updateReportStatus(reportId, status, cachedToken)) {
                is ForumResult.Success -> {
                    _toastMessage.value = "Report marked as $status."
                    loadReports()
                }
                is ForumResult.Error -> _toastMessage.value = res.message
            }
        }
    }

    fun deleteReportedTarget(report: ForumReport) {
        if (!_isAdmin.value) return
        if (report.targetType.equals("reply", ignoreCase = true)) {
            viewModelScope.launch {
                when (val res = repository.deleteReply(report.targetId, cachedToken)) {
                    is ForumResult.Success -> {
                        _toastMessage.value = "Reported reply deleted."
                        updateReportStatus(report.id, "resolved")
                    }
                    is ForumResult.Error -> _toastMessage.value = res.message
                }
            }
        } else {
            viewModelScope.launch {
                when (val res = repository.deletePost(report.targetId, cachedToken)) {
                    is ForumResult.Success -> {
                        _toastMessage.value = "Reported post deleted."
                        updateReportStatus(report.id, "resolved")
                        loadPosts()
                    }
                    is ForumResult.Error -> _toastMessage.value = res.message
                }
            }
        }
    }
}
