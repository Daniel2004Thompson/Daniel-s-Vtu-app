package com.example.data.model

object ForumConstants {
    const val CATEGORY_ANNOUNCEMENTS = "Announcements"
    const val CATEGORY_INTEGRATIONS = "Integrations"
    const val CATEGORY_TROUBLESHOOTING = "Troubleshooting"
    const val CATEGORY_GENERAL = "General"

    val ALL_CATEGORIES = listOf(
        CATEGORY_ANNOUNCEMENTS,
        CATEGORY_INTEGRATIONS,
        CATEGORY_TROUBLESHOOTING,
        CATEGORY_GENERAL
    )

    val USER_CATEGORIES = listOf(
        CATEGORY_INTEGRATIONS,
        CATEGORY_TROUBLESHOOTING,
        CATEGORY_GENERAL
    )

    const val TITLE_MIN = 3
    const val TITLE_MAX = 120
    const val BODY_MIN = 5
    const val BODY_MAX = 3000
    const val REPLY_MIN = 1
    const val REPLY_MAX = 3000
    const val REPORT_REASON_MIN = 5
    const val REPORT_REASON_MAX = 500
    const val QUOTE_SNIPPET_MAX = 120
}

data class ForumPost(
    val id: String,
    val userId: String,
    val authorName: String,
    val title: String,
    val body: String,
    val category: String,
    val isPinned: Boolean,
    val likesCount: Int,
    val repliesCount: Int,
    val isLikedByMe: Boolean,
    val createdAt: String,
    val updatedAt: String,
    val authorAvatarUrl: String = ""
)

data class ForumReply(
    val id: String,
    val postId: String,
    val userId: String,
    val authorName: String,
    val body: String,
    val createdAt: String,
    val updatedAt: String,
    val authorAvatarUrl: String = ""
)

data class ForumReport(
    val id: String,
    val reporterId: String,
    val targetType: String,
    val targetId: String,
    val reason: String,
    val status: String,
    val createdAt: String
)

data class QuoteTarget(
    val authorName: String,
    val snippet: String
) {
    fun toQuotePrefix(): String {
        val safeAuthor = authorName.replace("\n", " ").replace(":", "").trim().ifBlank { "Member" }.take(40)
        val safeSnippet = snippet.replace(Regex("\\s+"), " ").trim().let {
            if (it.length > ForumConstants.QUOTE_SNIPPET_MAX) {
                it.take(ForumConstants.QUOTE_SNIPPET_MAX - 1).trimEnd() + "…"
            } else {
                it
            }
        }
        return "> $safeAuthor: $safeSnippet\n\n"
    }
}

data class ParsedForumMessage(
    val quoteAuthor: String? = null,
    val quoteText: String? = null,
    val messageBody: String
)

object ForumQuoteHelper {
    private val QUOTED_HEADER_REGEX = Regex("^>\\s*([^:\\n]{1,50}):\\s*(.+)\\s*$")

    /**
     * Strips any leading quote line so replying to an already-quoted reply quotes
     * the actual message text instead of nesting quotes.
     */
    fun stripLeadingQuote(rawBody: String): String {
        val trimmed = rawBody.trimStart()
        if (!trimmed.startsWith("> ")) return rawBody.trim()
        val blankSplit = trimmed.indexOf("\n\n")
        if (blankSplit != -1) {
            return trimmed.substring(blankSplit + 2).trim()
        }
        val singleNewline = trimmed.indexOf('\n')
        return if (singleNewline != -1) {
            trimmed.substring(singleNewline + 1).trim()
        } else {
            trimmed.removePrefix("> ").trim()
        }
    }

    fun buildQuoteTarget(authorName: String, rawBody: String): QuoteTarget {
        val cleanText = stripLeadingQuote(rawBody).replace(Regex("\\s+"), " ").trim()
        val snippet = if (cleanText.length > ForumConstants.QUOTE_SNIPPET_MAX) {
            cleanText.take(ForumConstants.QUOTE_SNIPPET_MAX - 1).trimEnd() + "…"
        } else {
            cleanText
        }
        return QuoteTarget(
            authorName = authorName.ifBlank { "Member" },
            snippet = snippet
        )
    }

    fun composeReplyBody(quote: QuoteTarget?, replyText: String): String {
        val cleanReply = replyText.trim()
        if (quote == null) return cleanReply.take(ForumConstants.REPLY_MAX)
        val prefix = quote.toQuotePrefix()
        val maxReply = (ForumConstants.REPLY_MAX - prefix.length).coerceAtLeast(1)
        return prefix + cleanReply.take(maxReply)
    }

    fun parse(rawBody: String): ParsedForumMessage {
        val normalized = rawBody.replace("\r\n", "\n")
        if (!normalized.startsWith("> ")) {
            return ParsedForumMessage(messageBody = normalized)
        }
        val doubleNewline = normalized.indexOf("\n\n")
        val splitIndex = if (doubleNewline != -1) doubleNewline else normalized.indexOf('\n')
        if (splitIndex == -1) {
            return ParsedForumMessage(messageBody = normalized)
        }
        val firstLine = normalized.substring(0, splitIndex).lines().firstOrNull()?.trim().orEmpty()
        val restOffset = if (doubleNewline != -1) splitIndex + 2 else splitIndex + 1
        val bodyRest = normalized.substring(restOffset).trimStart('\n')
        if (bodyRest.isBlank()) {
            return ParsedForumMessage(messageBody = normalized)
        }
        val match = QUOTED_HEADER_REGEX.matchEntire(firstLine)
        return if (match != null) {
            ParsedForumMessage(
                quoteAuthor = match.groupValues[1].trim(),
                quoteText = match.groupValues[2].trim(),
                messageBody = bodyRest
            )
        } else {
            ParsedForumMessage(
                quoteAuthor = null,
                quoteText = firstLine.removePrefix(">").trim(),
                messageBody = bodyRest
            )
        }
    }
}

sealed class ForumResult<out T> {
    data class Success<T>(val data: T) : ForumResult<T>()
    data class Error(val message: String, val httpCode: Int = 0) : ForumResult<Nothing>()
}
