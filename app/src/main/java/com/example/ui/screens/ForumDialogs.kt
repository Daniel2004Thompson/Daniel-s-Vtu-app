package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ForumConstants
import com.example.data.model.ForumPost
import com.example.data.model.ForumReport
import com.example.ui.theme.StatusFailed
import com.example.ui.theme.VtuCyan
import com.example.ui.theme.VtuGoldAccent
import com.example.ui.theme.VtuGreenDark
import com.example.ui.theme.VtuGreenLight
import com.example.ui.theme.VtuGreenPrimary
import com.example.ui.viewmodel.ForumUiState
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

fun formatForumTimestamp(raw: String): String {
    if (raw.isBlank() || raw == "null") return ""
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'"
    )
    for (p in patterns) {
        runCatching {
            val parser = SimpleDateFormat(p, Locale.US)
            if (p.endsWith("'Z'")) parser.timeZone = TimeZone.getTimeZone("UTC")
            val date = parser.parse(raw) ?: return@runCatching null
            val out = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
            return out.format(date)
        }
    }
    return raw.take(16).replace("T", " ")
}

fun isQuickChatPost(post: ForumPost): Boolean {
    val cleanTitle = post.title.trim().removeSuffix("...").removeSuffix("…").trim()
    val cleanBody = post.body.trim()
    if (cleanTitle.length < 3 || cleanBody.isEmpty()) return false
    return cleanBody.startsWith(cleanTitle)
}

@Composable
fun ForumCategoryBadge(category: String, modifier: Modifier = Modifier) {
    val (bgColor, textColor) = when (category) {
        ForumConstants.CATEGORY_ANNOUNCEMENTS -> VtuGoldAccent.copy(alpha = 0.2f) to VtuGoldAccent
        ForumConstants.CATEGORY_INTEGRATIONS -> VtuCyan.copy(alpha = 0.16f) to VtuCyan
        ForumConstants.CATEGORY_TROUBLESHOOTING -> StatusFailed.copy(alpha = 0.15f) to StatusFailed
        else -> VtuGreenLight to VtuGreenDark
    }
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(6.dp),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            if (category == ForumConstants.CATEGORY_ANNOUNCEMENTS) {
                Icon(
                    imageVector = Icons.Default.Campaign,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
            }
            Text(
                text = category,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
        }
    }
}

@Composable
fun ForumTopicEditorDialog(
    initialPost: ForumPost?,
    isAdmin: Boolean,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (title: String, body: String, category: String, onError: (String) -> Unit) -> Unit
) {
    val availableCategories = remember(isAdmin) {
        if (isAdmin) ForumConstants.ALL_CATEGORIES else ForumConstants.USER_CATEGORIES
    }
    var title by remember { mutableStateOf(initialPost?.title ?: "") }
    var body by remember { mutableStateOf(initialPost?.body ?: "") }
    var category by remember {
        mutableStateOf(
            initialPost?.category?.takeIf { it in availableCategories }
                ?: ForumConstants.CATEGORY_GENERAL
        )
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (initialPost == null) "New Community Topic" else "Edit Topic",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    IconButton(onClick = onDismiss, enabled = !isSubmitting) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Category",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    availableCategories.forEach { cat ->
                        val selected = category == cat
                        FilterChip(
                            selected = selected,
                            onClick = { category = cat },
                            label = { Text(cat, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = VtuGreenPrimary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("forum_category_option_$cat")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        if (it.length <= ForumConstants.TITLE_MAX) {
                            title = it
                            errorMsg = null
                        }
                    },
                    label = { Text("Title") },
                    placeholder = { Text("Brief summary of your topic") },
                    singleLine = true,
                    supportingText = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("3–120 characters", fontSize = 11.sp)
                            Text("${title.length}/${ForumConstants.TITLE_MAX}", fontSize = 11.sp)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("forum_topic_title_input")
                )

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = body,
                    onValueChange = {
                        if (it.length <= ForumConstants.BODY_MAX) {
                            body = it
                            errorMsg = null
                        }
                    },
                    label = { Text("Message") },
                    placeholder = { Text("Share details, questions, or ideas...") },
                    minLines = 4,
                    maxLines = 8,
                    supportingText = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("5–3000 characters", fontSize = 11.sp)
                            Text("${body.length}/${ForumConstants.BODY_MAX}", fontSize = 11.sp)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("forum_topic_body_input")
                )

                if (errorMsg != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = errorMsg!!,
                        color = StatusFailed,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            val t = title.trim()
                            val b = body.trim()
                            when {
                                t.length !in ForumConstants.TITLE_MIN..ForumConstants.TITLE_MAX ->
                                    errorMsg = "Title must be 3–120 characters."
                                b.length !in ForumConstants.BODY_MIN..ForumConstants.BODY_MAX ->
                                    errorMsg = "Message must be 5–3000 characters."
                                else -> onSubmit(t, b, category) { err -> errorMsg = err }
                            }
                        },
                        enabled = !isSubmitting,
                        colors = ButtonDefaults.buttonColors(containerColor = VtuGreenPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("forum_topic_submit_button")
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Text(if (initialPost == null) "Post Topic" else "Save Changes")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ForumEditReplyDialog(
    initialBody: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String, (String) -> Unit) -> Unit
) {
    var body by remember { mutableStateOf(initialBody) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text("Edit Reply", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(
                    value = body,
                    onValueChange = {
                        if (it.length <= ForumConstants.REPLY_MAX) {
                            body = it
                            errorMsg = null
                        }
                    },
                    minLines = 3,
                    maxLines = 8,
                    supportingText = {
                        Text("${body.length}/${ForumConstants.REPLY_MAX}", fontSize = 11.sp)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("forum_edit_reply_input")
                )
                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        color = StatusFailed,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = body.trim()
                    if (trimmed.isEmpty()) {
                        errorMsg = "Reply cannot be empty."
                    } else {
                        onSubmit(trimmed) { err -> errorMsg = err }
                    }
                },
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = VtuGreenPrimary),
                modifier = Modifier.testTag("forum_edit_reply_save")
            ) {
                Text(if (isSubmitting) "Saving..." else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ForumReportDialog(
    targetLabel: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String, (String) -> Unit) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        icon = { Icon(Icons.Default.Flag, contentDescription = null, tint = StatusFailed) },
        title = { Text("Report $targetLabel", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    text = "Tell our moderators why this $targetLabel violates community guidelines.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = reason,
                    onValueChange = {
                        if (it.length <= ForumConstants.REPORT_REASON_MAX) {
                            reason = it
                            errorMsg = null
                        }
                    },
                    placeholder = { Text("Enter reason...") },
                    minLines = 3,
                    maxLines = 5,
                    supportingText = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("5–500 characters", fontSize = 11.sp)
                            Text("${reason.length}/${ForumConstants.REPORT_REASON_MAX}", fontSize = 11.sp)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("forum_report_reason_input")
                )
                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        color = StatusFailed,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = reason.trim()
                    if (clean.length !in ForumConstants.REPORT_REASON_MIN..ForumConstants.REPORT_REASON_MAX) {
                        errorMsg = "Reason must be 5–500 characters."
                    } else {
                        onSubmit(clean) { err -> errorMsg = err }
                    }
                },
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = StatusFailed),
                modifier = Modifier.testTag("forum_report_submit_button")
            ) {
                Text(if (isSubmitting) "Sending..." else "Submit Report")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ForumConfirmDeleteDialog(
    itemLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Delete, contentDescription = null, tint = StatusFailed) },
        title = { Text("Delete $itemLabel?", fontWeight = FontWeight.Bold) },
        text = { Text("This action cannot be undone.") },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = StatusFailed),
                modifier = Modifier.testTag("forum_confirm_delete_button")
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ForumReportsReviewDialog(
    reportsState: ForumUiState<List<ForumReport>>,
    onRefresh: () -> Unit,
    onUpdateStatus: (reportId: String, status: String) -> Unit,
    onDeleteTarget: (ForumReport) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .padding(horizontal = 16.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Flag,
                            contentDescription = null,
                            tint = StatusFailed,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Moderation Reports",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close reports")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                when (reportsState) {
                    is ForumUiState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = VtuGreenPrimary)
                        }
                    }
                    is ForumUiState.Error -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp)
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = StatusFailed)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(reportsState.message, style = MaterialTheme.typography.bodySmall)
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(onClick = onRefresh) { Text("Retry") }
                        }
                    }
                    is ForumUiState.Success -> {
                        if (reportsState.data.isEmpty()) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp)
                            ) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = VtuGreenPrimary,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("No reports to review", fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Community looks clear.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(reportsState.data, key = { it.id }) { report ->
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                        ),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${report.targetType.uppercase()} • ${report.status.uppercase()}",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (report.status.equals("resolved", true)) VtuGreenPrimary else VtuGoldAccent
                                                )
                                                Text(
                                                    text = formatForumTimestamp(report.createdAt),
                                                    fontSize = 10.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = report.reason,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.horizontalScroll(rememberScrollState())
                                            ) {
                                                OutlinedButton(
                                                    onClick = { onUpdateStatus(report.id, "dismissed") }
                                                ) {
                                                    Text("Dismiss", fontSize = 11.sp)
                                                }
                                                Button(
                                                    onClick = { onUpdateStatus(report.id, "resolved") },
                                                    colors = ButtonDefaults.buttonColors(containerColor = VtuGreenPrimary)
                                                ) {
                                                    Text("Resolve", fontSize = 11.sp)
                                                }
                                                Button(
                                                    onClick = { onDeleteTarget(report) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = StatusFailed)
                                                ) {
                                                    Text("Delete ${report.targetType}", fontSize = 11.sp)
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

@Composable
fun ForumPinnedChip(modifier: Modifier = Modifier) {
    Surface(
        color = VtuGreenPrimary.copy(alpha = 0.14f),
        shape = RoundedCornerShape(6.dp),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Icon(
                imageVector = Icons.Default.PushPin,
                contentDescription = "Pinned",
                tint = VtuGreenPrimary,
                modifier = Modifier.size(11.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = "Pinned",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = VtuGreenPrimary
            )
        }
    }
}

@Composable
fun ForumQuoteCallout(
    quoteAuthor: String?,
    quoteText: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                color = VtuGreenPrimary.copy(alpha = 0.08f),
                shape = RoundedCornerShape(8.dp)
            )
            .padding(start = 0.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(42.dp)
                .background(VtuGreenPrimary, RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp))
        )
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            if (!quoteAuthor.isNullOrBlank()) {
                Text(
                    text = quoteAuthor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = VtuGreenPrimary
                )
            }
            ForumLinkifiedText(
                text = quoteText,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
    }
}
