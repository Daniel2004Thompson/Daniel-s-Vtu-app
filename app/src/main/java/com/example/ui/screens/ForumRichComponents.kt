package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.ApiNetworkClient
import com.example.ui.components.UserProfileAvatar
import com.example.ui.theme.VtuCyan
import com.example.ui.theme.VtuGoldAccent
import com.example.ui.theme.VtuGreenDark
import com.example.ui.theme.VtuGreenPrimary
import com.example.ui.theme.VtuPurple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import kotlin.math.abs

private val FORUM_AVATAR_CACHE = LruCache<String, ImageBitmap>(48)

private val FORUM_AVATAR_PALETTE = listOf(
    VtuGreenPrimary,
    VtuCyan,
    VtuPurple,
    VtuGoldAccent,
    VtuGreenDark,
    Color(0xFF0EA5E9),
    Color(0xFFEC4899),
    Color(0xFF14B8A6)
)

fun buildForumInitials(name: String?): String {
    val clean = name?.trim().orEmpty()
    if (clean.isEmpty()) return "M"
    val parts = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
    return if (parts.size >= 2) {
        "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
    } else {
        clean.take(2).uppercase()
    }
}

private fun avatarColorFor(key: String): Color {
    val idx = abs(key.hashCode()) % FORUM_AVATAR_PALETTE.size
    return FORUM_AVATAR_PALETTE[idx]
}

private suspend fun fetchRemoteBitmap(url: String): ImageBitmap? {
    if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) {
        return null
    }
    FORUM_AVATAR_CACHE.get(url)?.let { return it }
    return withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url(url).get().build()
            ApiNetworkClient.okHttpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val bytes = res.body?.bytes() ?: return@use null
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                if (bmp != null) {
                    FORUM_AVATAR_CACHE.put(url, bmp)
                }
                bmp
            }
        }.getOrNull()
    }
}

/**
 * WhatsApp/social-media-style avatar for forum posts and chat replies.
 * Uses the signed-in user's exact Home dashboard profile picture when `isCurrentUser == true`.
 */
@Composable
fun ForumMemberAvatar(
    userId: String,
    authorName: String,
    avatarUrl: String?,
    isCurrentUser: Boolean,
    currentUserEmail: String?,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    fontSize: TextUnit = 13.sp
) {
    val initials = remember(authorName) { buildForumInitials(authorName) }

    if (isCurrentUser) {
        UserProfileAvatar(
            initials = initials,
            userEmail = currentUserEmail,
            modifier = modifier,
            size = size,
            fontSize = fontSize
        )
        return
    }

    val safeUrl = avatarUrl?.trim()?.takeIf {
        it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
    }
    var remoteBitmap by remember(safeUrl) {
        mutableStateOf(safeUrl?.let { FORUM_AVATAR_CACHE.get(it) })
    }

    LaunchedEffect(safeUrl) {
        if (safeUrl != null && remoteBitmap == null) {
            remoteBitmap = fetchRemoteBitmap(safeUrl)
        }
    }

    val bgColor = remember(userId, authorName) {
        avatarColorFor(userId.ifBlank { authorName })
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        val bmp = remoteBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = "$authorName profile picture",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = initials,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = fontSize
            )
        }
    }
}

private val FORUM_URL_REGEX = Regex(
    "(?i)(https?://[^\\s<>\"']+|www\\.[^\\s<>\"']+)"
)

fun normalizeSafeHttpUrl(raw: String): String? {
    var trimmed = raw.trim()
    while (trimmed.isNotEmpty() && trimmed.last() in listOf('.', ',', ';', ':', '!', '?', ')', ']', '}', '\'', '"')) {
        trimmed = trimmed.dropLast(1)
    }
    if (trimmed.isEmpty()) return null
    val withScheme = if (trimmed.startsWith("www.", ignoreCase = true)) {
        "https://$trimmed"
    } else {
        trimmed
    }
    val lower = withScheme.lowercase()
    if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null
    val uri = runCatching { Uri.parse(withScheme) }.getOrNull() ?: return null
    val host = uri.host?.trim().orEmpty()
    if (host.isEmpty() || !host.contains('.')) return null
    return withScheme
}

fun openSafeExternalUrl(context: Context, rawUrl: String) {
    val safeUrl = normalizeSafeHttpUrl(rawUrl)
    if (safeUrl == null) {
        Toast.makeText(context, "Invalid or unsupported link.", Toast.LENGTH_SHORT).show()
        return
    }
    val opened = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    if (!opened) {
        Toast.makeText(context, "No browser app found to open this link.", Toast.LENGTH_SHORT).show()
    }
}

private fun buildLinkifiedAnnotatedString(
    text: String,
    linkColor: Color,
    onOpenUrl: (String) -> Unit
): AnnotatedString {
    return buildAnnotatedString {
        var cursor = 0
        for (match in FORUM_URL_REGEX.findAll(text)) {
            val start = match.range.first
            val rawCandidate = match.value
            var end = match.range.last + 1
            var displayUrl = rawCandidate
            while (displayUrl.isNotEmpty() && displayUrl.last() in listOf('.', ',', ';', ':', '!', '?', ')', ']', '}', '\'', '"')) {
                displayUrl = displayUrl.dropLast(1)
                end -= 1
            }
            val safeUrl = normalizeSafeHttpUrl(displayUrl)
            if (safeUrl == null) continue

            if (start > cursor) {
                append(text.substring(cursor, start))
            }
            val linkStart = length
            append(displayUrl)
            val linkEnd = length
            addLink(
                url = LinkAnnotation.Url(
                    url = safeUrl,
                    styles = TextLinkStyles(
                        style = SpanStyle(
                            color = linkColor,
                            textDecoration = TextDecoration.Underline,
                            fontWeight = FontWeight.Medium
                        )
                    ),
                    linkInteractionListener = { onOpenUrl(safeUrl) }
                ),
                start = linkStart,
                end = linkEnd
            )
            cursor = end
        }
        if (cursor < text.length) {
            append(text.substring(cursor))
        }
    }
}

@Composable
fun ForumLinkifiedText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    linkColor: Color = VtuCyan,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    val context = LocalContext.current
    val annotated = remember(text, linkColor) {
        buildLinkifiedAnnotatedString(text, linkColor) { url ->
            openSafeExternalUrl(context, url)
        }
    }
    Text(
        text = annotated,
        style = style.copy(color = color),
        maxLines = maxLines,
        overflow = overflow,
        modifier = modifier
    )
}
