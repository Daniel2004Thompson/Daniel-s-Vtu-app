package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ForumConstants
import com.example.data.model.ForumPost
import com.example.data.model.ForumQuoteHelper
import com.example.data.model.ForumReply
import com.example.data.model.QuoteTarget
import com.example.ui.theme.StatusFailed
import com.example.ui.theme.VtuGreenPrimary
import com.example.ui.viewmodel.ForumUiState

private sealed class ForumMessageActionTarget {
    data class PostTarget(val post: ForumPost) : ForumMessageActionTarget()
    data class ReplyTarget(val reply: ForumReply) : ForumMessageActionTarget()
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ForumTopicDetailScreen(
    post: ForumPost,
    repliesState: ForumUiState<List<ForumReply>>,
    currentUserId: String,
    isAdmin: Boolean,
    activeQuote: QuoteTarget?,
    isSubmitting: Boolean,
    onBack: () -> Unit,
    onRefreshReplies: () -> Unit,
    onToggleLike: () -> Unit,
    onTogglePin: () -> Unit,
    onSetQuote: (QuoteTarget?) -> Unit,
    onSendReply: (String, (Boolean, String?) -> Unit) -> Unit,
    onEditPost: (title: String, body: String, category: String, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
    onDeletePost: () -> Unit,
    onEditReply: (replyId: String, body: String, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
    onDeleteReply: (replyId: String) -> Unit,
    onSubmitReport: (targetType: String, targetId: String, reason: String, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit
) {
    BackHandler { onBack() }

    val haptics = LocalHapticFeedback.current
    var messageInput by remember { mutableStateOf("") }
    var sendError by remember { mutableStateOf<String?>(null) }

    var actionTarget by remember { mutableStateOf<ForumMessageActionTarget?>(null) }
    var editingPost by remember { mutableStateOf(false) }
    var editingReply by remember { mutableStateOf<ForumReply?>(null) }
    var confirmingDeletePost by remember { mutableStateOf(false) }
    var confirmingDeleteReply by remember { mutableStateOf<ForumReply?>(null) }
    var reportingTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    val quotePrefixLength = remember(activeQuote) { activeQuote?.toQuotePrefix()?.length ?: 0 }
    val maxInputLength = (ForumConstants.REPLY_MAX - quotePrefixLength).coerceAtLeast(1)
    val totalComposedLength = quotePrefixLength + messageInput.length

    val isPostOwner = currentUserId.isNotBlank() && post.userId == currentUserId

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = post.title,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Press & hold any message to reply",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("forum_detail_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to topics")
                    }
                },
                actions = {
                    IconButton(onClick = onRefreshReplies, modifier = Modifier.testTag("forum_detail_refresh")) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh replies")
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
                    if (activeQuote != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .background(
                                    VtuGreenPrimary.copy(alpha = 0.08f),
                                    RoundedCornerShape(10.dp)
                                )
                                .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Replying to ${activeQuote.authorName}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = VtuGreenPrimary
                                )
                                Text(
                                    text = activeQuote.snippet,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onSetQuote(null) },
                                modifier = Modifier.testTag("forum_cancel_quote")
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Cancel quote",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = messageInput,
                            onValueChange = {
                                if (it.length <= maxInputLength) {
                                    messageInput = it
                                    sendError = null
                                }
                            },
                            placeholder = { Text("Write a message...") },
                            maxLines = 4,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("forum_message_input")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                onSendReply(messageInput) { ok, err ->
                                    if (ok) {
                                        messageInput = ""
                                        sendError = null
                                    } else {
                                        sendError = err
                                    }
                                }
                            },
                            enabled = !isSubmitting && messageInput.trim().isNotEmpty(),
                            modifier = Modifier
                                .size(48.dp)
                                .background(
                                    if (!isSubmitting && messageInput.trim().isNotEmpty()) VtuGreenPrimary
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(14.dp)
                                )
                                .testTag("forum_send_reply_button")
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
                                    contentDescription = "Send reply",
                                    tint = if (messageInput.trim().isNotEmpty()) Color.White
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
                            text = sendError ?: if (activeQuote != null) "Quote included in reply" else "",
                            fontSize = 11.sp,
                            color = if (sendError != null) StatusFailed else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "$totalComposedLength/${ForumConstants.REPLY_MAX}",
                            fontSize = 11.sp,
                            color = if (totalComposedLength >= ForumConstants.REPLY_MAX) StatusFailed
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("forum_message_counter")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Opening topic post (long-press to Reply/Edit/Delete/Report/Pin)
            item(key = "topic_header") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = {},
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                actionTarget = ForumMessageActionTarget.PostTarget(post)
                            }
                        )
                        .testTag("forum_opening_post_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (post.isPinned) ForumPinnedChip()
                            ForumCategoryBadge(post.category)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = post.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${post.authorName}${formatForumTimestamp(post.createdAt).let { if (it.isNotBlank()) " • $it" else "" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = post.body,
                            style = MaterialTheme.typography.bodyMedium,
                            lineHeight = 22.sp
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = onToggleLike,
                                    modifier = Modifier.testTag("forum_detail_like_button")
                                ) {
                                    Icon(
                                        imageVector = if (post.isLikedByMe) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = if (post.isLikedByMe) "Unlike topic" else "Like topic",
                                        tint = if (post.isLikedByMe) StatusFailed else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "${post.likesCount}",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Icon(
                                    imageVector = Icons.Default.ChatBubbleOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${post.repliesCount}",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        onSetQuote(ForumQuoteHelper.buildQuoteTarget(post.authorName, post.body))
                                    },
                                    modifier = Modifier.testTag("forum_detail_reply_icon")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Reply,
                                        contentDescription = "Reply to topic",
                                        tint = VtuGreenPrimary
                                    )
                                }
                                if (isPostOwner) {
                                    IconButton(onClick = { editingPost = true }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit topic")
                                    }
                                }
                                if (isPostOwner || isAdmin) {
                                    IconButton(onClick = { confirmingDeletePost = true }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete topic", tint = StatusFailed)
                                    }
                                }
                                if (!isPostOwner) {
                                    IconButton(onClick = { reportingTarget = "post" to post.id }) {
                                        Icon(Icons.Default.Flag, contentDescription = "Report topic")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "replies_heading") {
                Text(
                    text = "Replies",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            when (repliesState) {
                is ForumUiState.Loading -> {
                    item(key = "replies_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = VtuGreenPrimary)
                        }
                    }
                }
                is ForumUiState.Error -> {
                    item(key = "replies_error") {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp)
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = StatusFailed)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(repliesState.message, style = MaterialTheme.typography.bodySmall)
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(onClick = onRefreshReplies) { Text("Retry") }
                        }
                    }
                }
                is ForumUiState.Success -> {
                    if (repliesState.data.isEmpty()) {
                        item(key = "replies_empty") {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp)
                            ) {
                                Icon(
                                    Icons.Default.ChatBubbleOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(34.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("No replies yet", fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Start the conversation below.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(repliesState.data, key = { it.id }) { reply ->
                            val parsed = remember(reply.body) { ForumQuoteHelper.parse(reply.body) }
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = {},
                                        onLongClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            actionTarget = ForumMessageActionTarget.ReplyTarget(reply)
                                        }
                                    )
                                    .testTag("forum_reply_card_${reply.id}")
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = reply.authorName,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = formatForumTimestamp(reply.createdAt),
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (!parsed.quoteText.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        ForumQuoteCallout(
                                            quoteAuthor = parsed.quoteAuthor,
                                            quoteText = parsed.quoteText
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = parsed.messageBody,
                                        style = MaterialTheme.typography.bodyMedium,
                                        lineHeight = 20.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Long-press action sheet (Reply with quoted preview + owner/admin actions)
    val target = actionTarget
    if (target != null) {
        ModalBottomSheet(onDismissRequest = { actionTarget = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                when (target) {
                    is ForumMessageActionTarget.PostTarget -> {
                        val p = target.post
                        val owner = currentUserId.isNotBlank() && p.userId == currentUserId
                        ListItem(
                            headlineContent = { Text("Reply with quote", fontWeight = FontWeight.SemiBold) },
                            leadingContent = { Icon(Icons.AutoMirrored.Filled.Reply, null, tint = VtuGreenPrimary) },
                            modifier = Modifier.combinedClickable(
                                onClick = {
                                    onSetQuote(ForumQuoteHelper.buildQuoteTarget(p.authorName, p.body))
                                    actionTarget = null
                                }
                            )
                        )
                        if (isAdmin) {
                            ListItem(
                                headlineContent = { Text(if (p.isPinned) "Unpin topic" else "Pin topic") },
                                leadingContent = { Icon(Icons.Default.PushPin, null, tint = VtuGreenPrimary) },
                                modifier = Modifier.combinedClickable(
                                    onClick = {
                                        actionTarget = null
                                        onTogglePin()
                                    }
                                )
                            )
                        }
                        if (owner) {
                            ListItem(
                                headlineContent = { Text("Edit topic") },
                                leadingContent = { Icon(Icons.Default.Edit, null) },
                                modifier = Modifier.combinedClickable(
                                    onClick = {
                                        actionTarget = null
                                        editingPost = true
                                    }
                                )
                            )
                        }
                        if (owner || isAdmin) {
                            ListItem(
                                headlineContent = { Text("Delete topic", color = StatusFailed) },
                                leadingContent = { Icon(Icons.Default.Delete, null, tint = StatusFailed) },
                                modifier = Modifier.combinedClickable(
                                    onClick = {
                                        actionTarget = null
                                        confirmingDeletePost = true
                                    }
                                )
                            )
                        }
                        if (!owner) {
                            ListItem(
                                headlineContent = { Text("Report topic", color = StatusFailed) },
                                leadingContent = { Icon(Icons.Default.Flag, null, tint = StatusFailed) },
                                modifier = Modifier.combinedClickable(
                                    onClick = {
                                        actionTarget = null
                                        reportingTarget = "post" to p.id
                                    }
                                )
                            )
                        }
                    }
                    is ForumMessageActionTarget.ReplyTarget -> {
                        val r = target.reply
                        val owner = currentUserId.isNotBlank() && r.userId == currentUserId
                        ListItem(
                            headlineContent = { Text("Reply with quote", fontWeight = FontWeight.SemiBold) },
                            leadingContent = { Icon(Icons.AutoMirrored.Filled.Reply, null, tint = VtuGreenPrimary) },
                            modifier = Modifier.combinedClickable(
                                onClick = {
                                    onSetQuote(ForumQuoteHelper.buildQuoteTarget(r.authorName, r.body))
                                    actionTarget = null
                                }
                            )
                        )
                        if (owner) {
                            ListItem(
                                headlineContent = { Text("Edit reply") },
                                leadingContent = { Icon(Icons.Default.Edit, null) },
                                modifier = Modifier.combinedClickable(
                                    onClick = {
                                        actionTarget = null
                                        editingReply = r
                                    }
                                )
                            )
                        }
                        if (owner || isAdmin) {
                            ListItem(
                                headlineContent = { Text("Delete reply", color = StatusFailed) },
                                leadingContent = { Icon(Icons.Default.Delete, null, tint = StatusFailed) },
                                modifier = Modifier.combinedClickable(
                                    onClick = {
                                        actionTarget = null
                                        confirmingDeleteReply = r
                                    }
                                )
                            )
                        }
                        if (!owner) {
                            ListItem(
                                headlineContent = { Text("Report reply", color = StatusFailed) },
                                leadingContent = { Icon(Icons.Default.Flag, null, tint = StatusFailed) },
                                modifier = Modifier.combinedClickable(
                                    onClick = {
                                        actionTarget = null
                                        reportingTarget = "reply" to r.id
                                    }
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    if (editingPost) {
        ForumTopicEditorDialog(
            initialPost = post,
            isAdmin = isAdmin,
            isSubmitting = isSubmitting,
            onDismiss = { editingPost = false },
            onSubmit = { t, b, cat, onErr ->
                onEditPost(t, b, cat, { editingPost = false }, onErr)
            }
        )
    }

    val replyToEdit = editingReply
    if (replyToEdit != null) {
        ForumEditReplyDialog(
            initialBody = replyToEdit.body,
            isSubmitting = isSubmitting,
            onDismiss = { editingReply = null },
            onSubmit = { newBody, onErr ->
                onEditReply(replyToEdit.id, newBody, { editingReply = null }, onErr)
            }
        )
    }

    if (confirmingDeletePost) {
        ForumConfirmDeleteDialog(
            itemLabel = "topic",
            onDismiss = { confirmingDeletePost = false },
            onConfirm = {
                confirmingDeletePost = false
                onDeletePost()
            }
        )
    }

    val replyToDelete = confirmingDeleteReply
    if (replyToDelete != null) {
        ForumConfirmDeleteDialog(
            itemLabel = "reply",
            onDismiss = { confirmingDeleteReply = null },
            onConfirm = {
                confirmingDeleteReply = null
                onDeleteReply(replyToDelete.id)
            }
        )
    }

    val reportPair = reportingTarget
    if (reportPair != null) {
        ForumReportDialog(
            targetLabel = reportPair.first,
            isSubmitting = isSubmitting,
            onDismiss = { reportingTarget = null },
            onSubmit = { reason, onErr ->
                onSubmitReport(reportPair.first, reportPair.second, reason, { reportingTarget = null }, onErr)
            }
        )
    }
}
