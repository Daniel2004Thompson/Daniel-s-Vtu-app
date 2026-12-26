package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.auth.SupabaseProvider
import com.example.data.model.ForumConstants
import com.example.data.model.ForumPost
import com.example.data.model.ForumQuoteHelper
import com.example.data.model.SupabaseUser
import com.example.ui.theme.StatusFailed
import com.example.ui.theme.VtuGreenPrimary
import com.example.ui.viewmodel.ForumUiState
import com.example.ui.viewmodel.ForumViewModel
import io.github.jan.supabase.auth.auth

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CommunityForumScreen(
    currentUser: SupabaseUser?,
    accessToken: String?,
    onBack: () -> Unit,
    forumViewModel: ForumViewModel = viewModel()
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val composerFocusRequester = remember { FocusRequester() }

    val resolvedUserId = remember(currentUser?.id) {
        runCatching {
            SupabaseProvider.client?.auth?.currentUserOrNull()?.id
                ?: SupabaseProvider.client?.auth?.currentSessionOrNull()?.user?.id
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: currentUser?.id.orEmpty()
    }
    val resolvedToken = accessToken?.takeIf { it.isNotBlank() }
        ?: runCatching { SupabaseProvider.client?.auth?.currentAccessTokenOrNull() }.getOrNull()
        ?: SupabaseProvider.activeUserAccessToken?.takeIf { it.isNotBlank() }

    val isAdmin by forumViewModel.isAdmin.collectAsState()
    val postsState by forumViewModel.postsState.collectAsState()
    val selectedCategory by forumViewModel.selectedCategory.collectAsState()
    val selectedPost by forumViewModel.selectedPost.collectAsState()
    val repliesState by forumViewModel.repliesState.collectAsState()
    val reportsState by forumViewModel.reportsState.collectAsState()
    val activeQuote by forumViewModel.activeQuote.collectAsState()
    val activeReplyPost by forumViewModel.activeReplyPost.collectAsState()
    val inlineReplies by forumViewModel.inlineReplies.collectAsState()
    val isSubmitting by forumViewModel.isSubmitting.collectAsState()
    val toastMessage by forumViewModel.toastMessage.collectAsState()
    val avatarUrls by forumViewModel.avatarUrls.collectAsState()

    var showCreateDialog by remember { mutableStateOf(false) }
    var showReportsDialog by remember { mutableStateOf(false) }
    var postPendingDelete by remember { mutableStateOf<ForumPost?>(null) }

    var composerInput by remember { mutableStateOf("") }
    var composerError by remember { mutableStateOf<String?>(null) }
    var replyMenuPostId by remember { mutableStateOf<String?>(null) }
    var replyMenuInlineReplyId by remember { mutableStateOf<String?>(null) }

    val activeQuotePrefixLen = remember(activeReplyPost) {
        activeReplyPost?.quote?.toQuotePrefix()?.length ?: 0
    }
    val maxComposerLen = (ForumConstants.BODY_MAX - activeQuotePrefixLen).coerceAtLeast(1)
    val totalComposerLen = activeQuotePrefixLen + composerInput.length

    LaunchedEffect(resolvedUserId, resolvedToken) {
        if (resolvedUserId.isNotBlank() && !resolvedToken.isNullOrBlank()) {
            forumViewModel.initialize(resolvedUserId, resolvedToken)
        }
    }

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            forumViewModel.clearToast()
        }
    }

    // Require login
    if (resolvedUserId.isBlank() || resolvedToken.isNullOrBlank()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Community Forum", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp)
            ) {
                Icon(
                    Icons.Default.Lock,
                    contentDescription = null,
                    tint = VtuGreenPrimary,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text("Sign in required", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Only logged-in members can view and participate in the Community Forum.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        return
    }

    // Topic detail view
    val openPost = selectedPost
    if (openPost != null) {
        ForumTopicDetailScreen(
            post = openPost,
            repliesState = repliesState,
            currentUserId = resolvedUserId,
            currentUserEmail = currentUser?.email,
            avatarUrls = avatarUrls,
            isAdmin = isAdmin,
            activeQuote = activeQuote,
            isSubmitting = isSubmitting,
            onBack = { forumViewModel.closePost() },
            onRefreshReplies = { forumViewModel.loadReplies(openPost.id) },
            onToggleLike = { forumViewModel.toggleLike(openPost) },
            onTogglePin = { forumViewModel.togglePin(openPost) },
            onSetQuote = { forumViewModel.setQuoteTarget(it) },
            onSendReply = { body, cb -> forumViewModel.sendReply(openPost.id, body, cb) },
            onEditPost = { t, b, cat, onSuccess, onErr ->
                forumViewModel.updatePost(openPost.id, t, b, cat) { ok, err ->
                    if (ok) onSuccess()
                    else if (err != null) onErr(err)
                }
            },
            onDeletePost = { forumViewModel.deletePost(openPost.id) },
            onEditReply = { rid, body, onSuccess, onErr ->
                forumViewModel.updateReply(rid, body) { ok, err ->
                    if (ok) onSuccess()
                    else if (err != null) onErr(err)
                }
            },
            onDeleteReply = { rid -> forumViewModel.deleteReply(openPost.id, rid) },
            onSubmitReport = { type, tid, reason, onSuccess, onErr ->
                forumViewModel.submitReport(type, tid, reason) { ok, err ->
                    if (ok) onSuccess()
                    else if (err != null) onErr(err)
                }
            }
        )
        return
    }

    val categories = listOf("All") + ForumConstants.ALL_CATEGORIES
    val currentUserDisplayName = currentUser?.fullName?.takeIf { it.isNotBlank() }
        ?: currentUser?.email?.substringBefore("@")
        ?: "You"

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Forum,
                                contentDescription = null,
                                tint = VtuGreenPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Community Forum", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        }
                        Text(
                            text = if (isAdmin) "Admin moderation enabled" else "Hold a chat to reply or send a message",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isAdmin) VtuGreenPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("forum_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (isAdmin) {
                        IconButton(
                            onClick = {
                                showReportsDialog = true
                                forumViewModel.loadReports()
                            },
                            modifier = Modifier.testTag("forum_admin_reports_button")
                        ) {
                            Icon(Icons.Default.Flag, contentDescription = "Review reports", tint = StatusFailed)
                        }
                    }
                    IconButton(
                        onClick = { forumViewModel.loadPosts() },
                        modifier = Modifier.testTag("forum_refresh_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh topics")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 4.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    val replyTarget = activeReplyPost
                    if (replyTarget != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .background(
                                    VtuGreenPrimary.copy(alpha = 0.1f),
                                    RoundedCornerShape(10.dp)
                                )
                                .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Replying to ${replyTarget.quote.authorName}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = VtuGreenPrimary
                                )
                                Text(
                                    text = replyTarget.quote.snippet,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    forumViewModel.clearInlineReplyTarget()
                                    composerError = null
                                },
                                modifier = Modifier.testTag("forum_feed_cancel_reply")
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Cancel reply",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        ForumMemberAvatar(
                            userId = resolvedUserId,
                            authorName = currentUserDisplayName,
                            avatarUrl = avatarUrls[resolvedUserId].orEmpty(),
                            isCurrentUser = true,
                            currentUserEmail = currentUser?.email,
                            size = 36.dp,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedTextField(
                            value = composerInput,
                            onValueChange = {
                                if (it.length <= maxComposerLen) {
                                    composerInput = it
                                    composerError = null
                                }
                            },
                            placeholder = {
                                Text(if (replyTarget != null) "Write a reply..." else "Write a message...")
                            },
                            maxLines = 4,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(composerFocusRequester)
                                .testTag("forum_feed_composer_input")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                if (replyTarget != null) {
                                    forumViewModel.sendInlineReply(replyTarget.postId, composerInput) { ok, err ->
                                        if (ok) {
                                            composerInput = ""
                                            composerError = null
                                        } else {
                                            composerError = err
                                        }
                                    }
                                } else {
                                    forumViewModel.sendQuickMessage(composerInput) { ok, err ->
                                        if (ok) {
                                            composerInput = ""
                                            composerError = null
                                        } else {
                                            composerError = err
                                        }
                                    }
                                }
                            },
                            enabled = !isSubmitting && composerInput.trim().isNotEmpty(),
                            modifier = Modifier
                                .size(48.dp)
                                .background(
                                    if (!isSubmitting && composerInput.trim().isNotEmpty()) VtuGreenPrimary
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(14.dp)
                                )
                                .testTag("forum_feed_send_button")
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    contentDescription = if (replyTarget != null) "Send reply" else "Send message",
                                    tint = if (composerInput.trim().isNotEmpty()) Color.White
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = composerError
                                ?: if (replyTarget != null) "Quote saved inside reply"
                                else "",
                            fontSize = 11.sp,
                            color = if (composerError != null) StatusFailed
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "$totalComposerLen/${ForumConstants.BODY_MAX}",
                            fontSize = 11.sp,
                            color = if (totalComposerLen >= ForumConstants.BODY_MAX) StatusFailed
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("forum_feed_composer_counter")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Category filter row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { forumViewModel.selectCategory(cat) },
                        label = { Text(cat, fontSize = 12.sp, fontWeight = FontWeight.Medium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = VtuGreenPrimary,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier.testTag("forum_filter_$cat")
                    )
                }
            }

            // Compact Start a Topic link row (above feed, matching screenshot)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("forum_new_topic_fab")
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = null,
                        tint = VtuGreenPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Start a topic",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VtuGreenPrimary
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            when (val state = postsState) {
                is ForumUiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = VtuGreenPrimary)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Loading topics...", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                is ForumUiState.Error -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp)
                    ) {
                        Icon(
                            Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = StatusFailed,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Could not load forum", fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = state.message,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedButton(
                            onClick = { forumViewModel.loadPosts() },
                            modifier = Modifier.testTag("forum_retry_button")
                        ) {
                            Text("Retry")
                        }
                    }
                }
                is ForumUiState.Success -> {
                    if (state.data.isEmpty()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp)
                        ) {
                            Icon(
                                Icons.Default.Forum,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (selectedCategory == "All") "No messages yet" else "No messages in $selectedCategory",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Write a message below or tap Start a topic.",
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = { showCreateDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = VtuGreenPrimary)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Start a topic")
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 12.dp,
                                bottom = 16.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(state.data, key = { it.id }) { post ->
                                val isPostOwner = resolvedUserId.isNotBlank() && post.userId == resolvedUserId
                                val canDelete = isAdmin || isPostOwner
                                val showTitle = !isQuickChatPost(post)
                                val postInlineReplies = inlineReplies[post.id].orEmpty()

                                Box(modifier = Modifier.fillMaxWidth()) {
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surface
                                        ),
                                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .combinedClickable(
                                                onClick = { forumViewModel.openPost(post) },
                                                onLongClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    replyMenuPostId = post.id
                                                }
                                            )
                                            .testTag("forum_post_card_${post.id}")
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    ForumMemberAvatar(
                                                        userId = post.userId,
                                                        authorName = post.authorName,
                                                        avatarUrl = post.authorAvatarUrl.ifBlank { avatarUrls[post.userId] },
                                                        isCurrentUser = isPostOwner,
                                                        currentUserEmail = currentUser?.email,
                                                        size = 34.dp,
                                                        fontSize = 12.sp
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Column {
                                                        Text(
                                                            text = if (isPostOwner) "You" else post.authorName,
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = formatForumTimestamp(post.createdAt),
                                                            fontSize = 10.sp,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    if (post.isPinned) ForumPinnedChip()
                                                    ForumCategoryBadge(post.category)
                                                }
                                            }
                                            if (showTitle) {
                                                Spacer(modifier = Modifier.height(8.dp))
                                                Text(
                                                    text = post.title,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            ForumLinkifiedText(
                                                text = post.body,
                                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 6,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        Icons.Default.ChatBubbleOutline,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(5.dp))
                                                    Text(
                                                        text = "${post.repliesCount} ${if (post.repliesCount == 1) "reply" else "replies"}",
                                                        fontSize = 12.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    IconButton(
                                                        onClick = { forumViewModel.toggleLike(post) },
                                                        modifier = Modifier.testTag("forum_like_${post.id}")
                                                    ) {
                                                        Icon(
                                                            imageVector = if (post.isLikedByMe) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                            contentDescription = if (post.isLikedByMe) "Unlike" else "Like",
                                                            tint = if (post.isLikedByMe) StatusFailed else MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                    Text(
                                                        text = "${post.likesCount}",
                                                        fontSize = 12.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    if (isAdmin) {
                                                        IconButton(onClick = { forumViewModel.togglePin(post) }) {
                                                            Icon(
                                                                Icons.Default.PushPin,
                                                                contentDescription = if (post.isPinned) "Unpin" else "Pin",
                                                                tint = if (post.isPinned) VtuGreenPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                    if (canDelete) {
                                                        IconButton(onClick = { postPendingDelete = post }) {
                                                            Icon(
                                                                Icons.Default.Delete,
                                                                contentDescription = "Delete topic",
                                                                tint = StatusFailed,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            // Show freshly sent inline replies right inside the card (WhatsApp style)
                                            if (postInlineReplies.isNotEmpty()) {
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    postInlineReplies.forEach { reply ->
                                                        val parsed = remember(reply.body) { ForumQuoteHelper.parse(reply.body) }
                                                        val isOwnReply = resolvedUserId.isNotBlank() && reply.userId == resolvedUserId
                                                        val bubbleColor = if (isOwnReply) {
                                                            VtuGreenPrimary.copy(alpha = 0.14f)
                                                        } else {
                                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                                        }
                                                        val bubbleShape = if (isOwnReply) {
                                                            RoundedCornerShape(topStart = 14.dp, topEnd = 4.dp, bottomStart = 14.dp, bottomEnd = 14.dp)
                                                        } else {
                                                            RoundedCornerShape(topStart = 4.dp, topEnd = 14.dp, bottomStart = 14.dp, bottomEnd = 14.dp)
                                                        }

                                                        Box(modifier = Modifier.fillMaxWidth()) {
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                horizontalArrangement = if (isOwnReply) Arrangement.End else Arrangement.Start,
                                                                verticalAlignment = Alignment.Top
                                                            ) {
                                                                if (!isOwnReply) {
                                                                    ForumMemberAvatar(
                                                                        userId = reply.userId,
                                                                        authorName = reply.authorName,
                                                                        avatarUrl = reply.authorAvatarUrl.ifBlank { avatarUrls[reply.userId] },
                                                                        isCurrentUser = false,
                                                                        currentUserEmail = currentUser?.email,
                                                                        size = 28.dp,
                                                                        fontSize = 10.sp,
                                                                        modifier = Modifier.padding(top = 2.dp)
                                                                    )
                                                                    Spacer(modifier = Modifier.width(6.dp))
                                                                }
                                                                Surface(
                                                                    color = bubbleColor,
                                                                    shape = bubbleShape,
                                                                    modifier = Modifier
                                                                        .weight(1f, fill = false)
                                                                        .combinedClickable(
                                                                            onClick = { forumViewModel.openPost(post) },
                                                                            onLongClick = {
                                                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                                replyMenuInlineReplyId = reply.id
                                                                            }
                                                                        )
                                                                ) {
                                                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                                                        Row(
                                                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                                            verticalAlignment = Alignment.CenterVertically
                                                                        ) {
                                                                            Text(
                                                                                text = if (isOwnReply) "You" else reply.authorName,
                                                                                fontSize = 11.sp,
                                                                                fontWeight = FontWeight.Bold,
                                                                                color = if (isOwnReply) VtuGreenPrimary else MaterialTheme.colorScheme.onSurface
                                                                            )
                                                                            Text(
                                                                                text = formatForumTimestamp(reply.createdAt),
                                                                                fontSize = 9.sp,
                                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                            )
                                                                        }
                                                                        if (!parsed.quoteText.isNullOrBlank()) {
                                                                            Spacer(modifier = Modifier.height(4.dp))
                                                                            ForumQuoteCallout(
                                                                                quoteAuthor = parsed.quoteAuthor,
                                                                                quoteText = parsed.quoteText
                                                                            )
                                                                        }
                                                                        Spacer(modifier = Modifier.height(4.dp))
                                                                        ForumLinkifiedText(
                                                                            text = parsed.messageBody,
                                                                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                                                                            color = MaterialTheme.colorScheme.onSurface
                                                                        )
                                                                    }
                                                                }
                                                                if (isOwnReply) {
                                                                    Spacer(modifier = Modifier.width(6.dp))
                                                                    ForumMemberAvatar(
                                                                        userId = reply.userId,
                                                                        authorName = reply.authorName,
                                                                        avatarUrl = reply.authorAvatarUrl.ifBlank { avatarUrls[reply.userId] },
                                                                        isCurrentUser = true,
                                                                        currentUserEmail = currentUser?.email,
                                                                        size = 28.dp,
                                                                        fontSize = 10.sp,
                                                                        modifier = Modifier.padding(top = 2.dp)
                                                                    )
                                                                }
                                                            }

                                                            DropdownMenu(
                                                                expanded = replyMenuInlineReplyId == reply.id,
                                                                onDismissRequest = { replyMenuInlineReplyId = null }
                                                            ) {
                                                                DropdownMenuItem(
                                                                    text = { Text("Reply", fontWeight = FontWeight.SemiBold) },
                                                                    leadingIcon = {
                                                                        Icon(
                                                                            Icons.AutoMirrored.Filled.Reply,
                                                                            contentDescription = null,
                                                                            tint = VtuGreenPrimary
                                                                        )
                                                                    },
                                                                    onClick = {
                                                                        replyMenuInlineReplyId = null
                                                                        forumViewModel.setInlineReplyTarget(post.id, reply.authorName, reply.body)
                                                                        runCatching { composerFocusRequester.requestFocus() }
                                                                    }
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Small floating "Reply" box shown on press-and-hold of any post/admin chat
                                    DropdownMenu(
                                        expanded = replyMenuPostId == post.id,
                                        onDismissRequest = { replyMenuPostId = null },
                                        modifier = Modifier.testTag("forum_post_reply_menu_${post.id}")
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Reply", fontWeight = FontWeight.SemiBold) },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.Reply,
                                                    contentDescription = null,
                                                    tint = VtuGreenPrimary
                                                )
                                            },
                                            onClick = {
                                                replyMenuPostId = null
                                                forumViewModel.setInlineReplyTarget(post.id, post.authorName, post.body)
                                                runCatching { composerFocusRequester.requestFocus() }
                                            },
                                            modifier = Modifier.testTag("forum_post_reply_option_${post.id}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        ForumTopicEditorDialog(
            initialPost = null,
            isAdmin = isAdmin,
            isSubmitting = isSubmitting,
            onDismiss = { showCreateDialog = false },
            onSubmit = { title, body, category, onErr ->
                forumViewModel.createPost(title, body, category) { ok, err ->
                    if (ok) showCreateDialog = false
                    else if (err != null) onErr(err)
                }
            }
        )
    }

    val deleteTarget = postPendingDelete
    if (deleteTarget != null) {
        ForumConfirmDeleteDialog(
            itemLabel = "topic",
            onDismiss = { postPendingDelete = null },
            onConfirm = {
                postPendingDelete = null
                forumViewModel.deletePost(deleteTarget.id)
            }
        )
    }

    if (showReportsDialog) {
        ForumReportsReviewDialog(
            reportsState = reportsState,
            onRefresh = { forumViewModel.loadReports() },
            onUpdateStatus = { id, status -> forumViewModel.updateReportStatus(id, status) },
            onDeleteTarget = { report -> forumViewModel.deleteReportedTarget(report) },
            onDismiss = { showReportsDialog = false }
        )
    }
}
