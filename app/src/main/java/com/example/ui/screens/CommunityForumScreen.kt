package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChatBubbleOutline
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import com.example.data.model.SupabaseUser
import com.example.ui.theme.StatusFailed
import com.example.ui.theme.VtuGreenPrimary
import com.example.ui.viewmodel.ForumUiState
import com.example.ui.viewmodel.ForumViewModel
import io.github.jan.supabase.auth.auth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityForumScreen(
    currentUser: SupabaseUser?,
    accessToken: String?,
    onBack: () -> Unit,
    forumViewModel: ForumViewModel = viewModel()
) {
    val context = LocalContext.current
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
    val isSubmitting by forumViewModel.isSubmitting.collectAsState()
    val toastMessage by forumViewModel.toastMessage.collectAsState()

    var showCreateDialog by remember { mutableStateOf(false) }
    var showReportsDialog by remember { mutableStateOf(false) }
    var postPendingDelete by remember { mutableStateOf<ForumPost?>(null) }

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

    Scaffold(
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
                            text = if (isAdmin) "Admin moderation enabled" else "Discuss integrations, tips & support",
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
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = VtuGreenPrimary,
                contentColor = Color.White,
                modifier = Modifier.testTag("forum_new_topic_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "New topic")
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
                    .padding(horizontal = 16.dp, vertical = 10.dp),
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
                                text = if (selectedCategory == "All") "No topics yet" else "No topics in $selectedCategory",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Be the first to start a discussion with the community.",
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
                                Text("New Topic")
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 12.dp,
                                bottom = 88.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(state.data, key = { it.id }) { post ->
                                val canDelete = isAdmin || (resolvedUserId.isNotBlank() && post.userId == resolvedUserId)
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { forumViewModel.openPost(post) }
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
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (post.isPinned) ForumPinnedChip()
                                                ForumCategoryBadge(post.category)
                                            }
                                            Text(
                                                text = formatForumTimestamp(post.createdAt),
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = post.title,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = post.body,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "By ${post.authorName}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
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
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Icon(
                                                    Icons.Default.ChatBubbleOutline,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "${post.repliesCount}",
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
