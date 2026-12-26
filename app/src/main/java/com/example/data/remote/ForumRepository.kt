package com.example.data.remote

import com.example.auth.SupabaseProvider
import io.github.jan.supabase.auth.auth
import com.example.data.model.ForumConstants
import com.example.data.model.ForumPost
import com.example.data.model.ForumReply
import com.example.data.model.ForumReport
import com.example.data.model.ForumResult
import com.example.util.SecurityVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Supabase PostgREST repository for the Community Forum tables:
 * forum_admins, forum_posts, forum_replies, forum_likes, forum_reports.
 *
 * Security rules:
 * - Always authenticates with the signed-in user's session JWT.
 * - Never sends author_name in any POST or PATCH payload (the database sets the author).
 */
class ForumRepository {

    private val client = ApiNetworkClient.okHttpClient
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun baseUrl(): String = SecurityVault.supabaseUrl()

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun resolveSessionToken(explicitToken: String?): String? {
        val fromExplicit = explicitToken
            ?.trim()
            ?.removePrefix("Bearer ")
            ?.removePrefix("bearer ")
            ?.trim()
            ?.takeIf { it.startsWith("ey") }
        if (fromExplicit != null) return fromExplicit

        val fromClient = runCatching {
            SupabaseProvider.client?.auth?.currentAccessTokenOrNull()
        }.getOrNull()?.trim()?.takeIf { it.startsWith("ey") }
        if (fromClient != null) return fromClient

        return SupabaseProvider.activeUserAccessToken?.trim()?.takeIf { it.startsWith("ey") }
    }

    private fun request(
        method: String,
        targetPath: String,
        token: String,
        body: JSONObject? = null,
        prefer: String? = null
    ): Pair<Int, String> {
        val url = "${baseUrl()}$targetPath"
        val builder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
        if (!prefer.isNullOrBlank()) {
            builder.header("Prefer", prefer)
        }
        when (method.uppercase()) {
            "GET" -> builder.get()
            "POST" -> builder.post((body ?: JSONObject()).toString().toRequestBody(jsonMediaType))
            "PATCH" -> builder.patch((body ?: JSONObject()).toString().toRequestBody(jsonMediaType))
            "DELETE" -> builder.delete()
        }
        client.newCall(builder.build()).execute().use { res ->
            return Pair(res.code, res.body?.string().orEmpty())
        }
    }

    private fun formatError(code: Int, rawBody: String, fallback: String): String {
        val parsed = runCatching { JSONObject(rawBody) }.getOrNull()
        val msg = parsed?.optString("message").orEmpty()
            .ifBlank { parsed?.optString("error").orEmpty() }
            .ifBlank { parsed?.optString("details").orEmpty() }
        val hint = parsed?.optString("hint").orEmpty()
        val pgCode = parsed?.optString("code").orEmpty()

        return when {
            code == 401 && msg.isBlank() -> "Your session has expired. Please sign in again."
            code == 403 -> if (msg.isNotBlank()) "Not allowed: $msg" else "You do not have permission for this action."
            pgCode == "42P01" || pgCode == "PGRST205" ->
                "Forum table is missing in the database: ${msg.ifBlank { fallback }}"
            pgCode == "PGRST204" ->
                "Database column mismatch: ${msg.ifBlank { fallback }}"
            pgCode == "23505" ->
                "You have already completed this action."
            pgCode == "42501" ->
                if (msg.isNotBlank()) "Permission denied: $msg" else "Permission denied by database rules."
            msg.isNotBlank() && hint.isNotBlank() -> "$msg ($hint)"
            msg.isNotBlank() -> msg
            rawBody.isNotBlank() && rawBody.length < 220 -> rawBody.trim()
            else -> "$fallback (HTTP $code)"
        }
    }

    private fun extractNotNullColumn(rawBody: String): String? {
        val obj = runCatching { JSONObject(rawBody) }.getOrNull() ?: return null
        if (obj.optString("code") != "23502") return null
        val msg = obj.optString("message")
        val match = Regex("column \"([^\"]+)\"").find(msg)
        return match?.groupValues?.getOrNull(1)
    }

    suspend fun checkIsAdmin(userId: String, accessToken: String?): ForumResult<Boolean> =
        withContext(Dispatchers.IO) {
            val token = resolveSessionToken(accessToken)
                ?: return@withContext ForumResult.Error("Please sign in to access the Community Forum.", 401)
            if (userId.isBlank()) {
                return@withContext ForumResult.Success(false)
            }
            try {
                val (code, body) = request(
                    "GET",
                    "/rest/v1/forum_admins?user_id=eq.${encode(userId)}&select=*&limit=1",
                    token
                )
                if (code in 200..299) {
                    val arr = runCatching { JSONArray(body.ifBlank { "[]" }) }.getOrNull()
                    ForumResult.Success((arr?.length() ?: 0) > 0)
                } else {
                    // Do not block regular forum browsing if forum_admins hides non-admin reads with 403/401
                    if (code == 403) ForumResult.Success(false)
                    else ForumResult.Error(formatError(code, body, "Could not verify admin status"), code)
                }
            } catch (e: Throwable) {
                ForumResult.Error(e.message ?: "Network error while checking admin status")
            }
        }

    suspend fun fetchPosts(
        currentUserId: String,
        accessToken: String?,
        categoryFilter: String? = null
    ): ForumResult<List<ForumPost>> = withContext(Dispatchers.IO) {
        val token = resolveSessionToken(accessToken)
            ?: return@withContext ForumResult.Error("Please sign in to access the Community Forum.", 401)
        try {
            val catQuery = if (!categoryFilter.isNullOrBlank() && categoryFilter != "All") {
                "&category=eq.${encode(categoryFilter)}"
            } else {
                ""
            }
            val (postCode, postBody) = request(
                "GET",
                "/rest/v1/forum_posts?select=*${catQuery}&order=is_pinned.desc,created_at.desc",
                token
            )
            // Fallback without is_pinned ordering if column is absent or named differently
            val finalCode: Int
            val finalBody: String
            if (postCode in 200..299) {
                finalCode = postCode
                finalBody = postBody
            } else if (postCode == 400 && postBody.contains("is_pinned", ignoreCase = true)) {
                val retry = request(
                    "GET",
                    "/rest/v1/forum_posts?select=*${catQuery}&order=created_at.desc",
                    token
                )
                finalCode = retry.first
                finalBody = retry.second
            } else {
                finalCode = postCode
                finalBody = postBody
            }

            if (finalCode !in 200..299) {
                return@withContext ForumResult.Error(
                    formatError(finalCode, finalBody, "Failed to load forum topics"),
                    finalCode
                )
            }

            val postsArray = runCatching { JSONArray(finalBody.ifBlank { "[]" }) }.getOrNull()
                ?: return@withContext ForumResult.Error("Invalid response format from forum_posts.")

            // Live likes & replies counts from tables
            val likeCounts = mutableMapOf<String, Int>()
            val myLikedPostIds = mutableSetOf<String>()
            runCatching {
                val (lc, lb) = request("GET", "/rest/v1/forum_likes?select=post_id,user_id", token)
                if (lc in 200..299) {
                    val likesArr = JSONArray(lb.ifBlank { "[]" })
                    for (i in 0 until likesArr.length()) {
                        val row = likesArr.optJSONObject(i) ?: continue
                        val pid = row.optString("post_id")
                        if (pid.isNotBlank()) {
                            likeCounts[pid] = (likeCounts[pid] ?: 0) + 1
                            if (currentUserId.isNotBlank() && row.optString("user_id") == currentUserId) {
                                myLikedPostIds.add(pid)
                            }
                        }
                    }
                }
            }

            val replyCounts = mutableMapOf<String, Int>()
            runCatching {
                val (rc, rb) = request("GET", "/rest/v1/forum_replies?select=post_id", token)
                if (rc in 200..299) {
                    val repArr = JSONArray(rb.ifBlank { "[]" })
                    for (i in 0 until repArr.length()) {
                        val row = repArr.optJSONObject(i) ?: continue
                        val pid = row.optString("post_id")
                        if (pid.isNotBlank()) {
                            replyCounts[pid] = (replyCounts[pid] ?: 0) + 1
                        }
                    }
                }
            }

            val posts = mutableListOf<ForumPost>()
            for (i in 0 until postsArray.length()) {
                val obj = postsArray.optJSONObject(i) ?: continue
                posts.add(parsePost(obj, likeCounts, replyCounts, myLikedPostIds))
            }
            // Ensure pinned posts appear at the top even if server fallback lacked is_pinned sort
            posts.sortWith(compareByDescending<ForumPost> { it.isPinned }.thenByDescending { it.createdAt })
            ForumResult.Success(posts)
        } catch (e: Throwable) {
            ForumResult.Error(e.message ?: "Network error while loading topics.")
        }
    }

    private fun parsePost(
        obj: JSONObject,
        likeCounts: Map<String, Int> = emptyMap(),
        replyCounts: Map<String, Int> = emptyMap(),
        myLikedPostIds: Set<String> = emptySet()
    ): ForumPost {
        val id = obj.optString("id")
        val userId = obj.optString("user_id").ifBlank { obj.optString("author_id") }
        val authorName = obj.optString("author_name").takeIf { it.isNotBlank() && it != "null" } ?: "Member"
        val body = obj.optString("body").ifBlank { obj.optString("content") }
        val isPinned = when {
            obj.has("is_pinned") && !obj.isNull("is_pinned") -> obj.optBoolean("is_pinned", false)
            obj.has("pinned") && !obj.isNull("pinned") -> obj.optBoolean("pinned", false)
            else -> false
        }
        val dbLikes = when {
            obj.has("likes_count") && !obj.isNull("likes_count") -> obj.optInt("likes_count", 0)
            obj.has("like_count") && !obj.isNull("like_count") -> obj.optInt("like_count", 0)
            else -> 0
        }
        val dbReplies = when {
            obj.has("replies_count") && !obj.isNull("replies_count") -> obj.optInt("replies_count", 0)
            obj.has("reply_count") && !obj.isNull("reply_count") -> obj.optInt("reply_count", 0)
            else -> 0
        }
        return ForumPost(
            id = id,
            userId = userId,
            authorName = authorName,
            title = obj.optString("title"),
            body = body,
            category = obj.optString("category").ifBlank { ForumConstants.CATEGORY_GENERAL },
            isPinned = isPinned,
            likesCount = likeCounts[id] ?: dbLikes,
            repliesCount = replyCounts[id] ?: dbReplies,
            isLikedByMe = id in myLikedPostIds,
            createdAt = obj.optString("created_at"),
            updatedAt = obj.optString("updated_at"),
            authorAvatarUrl = obj.optString("author_avatar_url")
                .ifBlank { obj.optString("avatar_url") }
                .takeIf { it.isNotBlank() && it != "null" }
                .orEmpty()
        )
    }

    private fun parseReply(obj: JSONObject): ForumReply {
        return ForumReply(
            id = obj.optString("id"),
            postId = obj.optString("post_id"),
            userId = obj.optString("user_id").ifBlank { obj.optString("author_id") },
            authorName = obj.optString("author_name").takeIf { it.isNotBlank() && it != "null" } ?: "Member",
            body = obj.optString("body").ifBlank { obj.optString("content") },
            createdAt = obj.optString("created_at"),
            updatedAt = obj.optString("updated_at"),
            authorAvatarUrl = obj.optString("author_avatar_url")
                .ifBlank { obj.optString("avatar_url") }
                .takeIf { it.isNotBlank() && it != "null" }
                .orEmpty()
        )
    }

    /**
     * Best-effort lookup of avatar URLs from public.profiles for forum participants.
     * Silently returns an empty map if RLS prevents reading other profiles.
     */
    suspend fun fetchProfileAvatars(
        userIds: Collection<String>,
        accessToken: String?
    ): Map<String, String> = withContext(Dispatchers.IO) {
        val token = resolveSessionToken(accessToken) ?: return@withContext emptyMap()
        val unique = userIds.map { it.trim() }.filter { it.isNotBlank() && it != "null" }.distinct().take(50)
        if (unique.isEmpty()) return@withContext emptyMap()
        val result = mutableMapOf<String, String>()
        runCatching {
            val inList = unique.joinToString(",") { encode(it) }
            val (code, body) = request(
                "GET",
                "/rest/v1/profiles?select=id,avatar_url&id=in.($inList)",
                token
            )
            if (code in 200..299) {
                val arr = JSONArray(body.ifBlank { "[]" })
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val url = obj.optString("avatar_url")
                    if (id.isNotBlank() && url.isNotBlank() && url != "null" &&
                        (url.startsWith("https://", true) || url.startsWith("http://", true))
                    ) {
                        result[id] = url
                    }
                }
            }
        }
        result
    }

    suspend fun createPost(
        title: String,
        body: String,
        category: String,
        currentUserId: String,
        accessToken: String?
    ): ForumResult<ForumPost> = withContext(Dispatchers.IO) {
        val token = resolveSessionToken(accessToken)
            ?: return@withContext ForumResult.Error("Please sign in to create a topic.", 401)
        try {
            // Never send author_name — database sets the author!
            val payload = JSONObject()
                .put("title", title.trim())
                .put("body", body.trim())
                .put("category", category)

            var (code, resBody) = request(
                "POST",
                "/rest/v1/forum_posts",
                token,
                payload,
                prefer = "return=representation"
            )
            val missingCol = extractNotNullColumn(resBody)
            if (code == 400 && (missingCol == "user_id" || missingCol == "author_id") && currentUserId.isNotBlank()) {
                payload.put(missingCol, currentUserId)
                val retry = request(
                    "POST",
                    "/rest/v1/forum_posts",
                    token,
                    payload,
                    prefer = "return=representation"
                )
                code = retry.first
                resBody = retry.second
            }
            if (code !in 200..299) {
                return@withContext ForumResult.Error(formatError(code, resBody, "Failed to create topic"), code)
            }
            val arr = runCatching { JSONArray(resBody.ifBlank { "[]" }) }.getOrNull()
            val row = arr?.optJSONObject(0) ?: return@withContext ForumResult.Error("Topic created but no row returned.")
            ForumResult.Success(parsePost(row))
        } catch (e: Throwable) {
            ForumResult.Error(e.message ?: "Network error while creating topic.")
        }
    }

    suspend fun updatePost(
        postId: String,
        title: String,
        body: String,
        category: String,
        accessToken: String?
    ): ForumResult<ForumPost> = withContext(Dispatchers.IO) {
        val token = resolveSessionToken(accessToken)
            ?: return@withContext ForumResult.Error("Please sign in to edit this topic.", 401)
        try {
            // Never send author_name
            val payload = JSONObject()
                .put("title", title.trim())
                .put("body", body.trim())
                .put("category", category)
            val (code, resBody) = request(
                "PATCH",
                "/rest/v1/forum_posts?id=eq.${encode(postId)}",
                token,
                payload,
                prefer = "return=representation"
            )
            if (code !in 200..299) {
                return@withContext ForumResult.Error(formatError(code, resBody, "Failed to update topic"), code)
            }
            val arr = runCatching { JSONArray(resBody.ifBlank { "[]" }) }.getOrNull()
            val row = arr?.optJSONObject(0)
                ?: return@withContext ForumResult.Error("Topic was not updated. Check your permissions.", 403)
            ForumResult.Success(parsePost(row))
        } catch (e: Throwable) {
            ForumResult.Error(e.message ?: "Network error while updating topic.")
        }
    }

    suspend fun setPostPinned(
        postId: String,
        pinned: Boolean,
        accessToken: String?
    ): ForumResult<Boolean> = withContext(Dispatchers.IO) {
        val token = resolveSessionToken(accessToken)
            ?: return@withContext ForumResult.Error("Please sign in as an admin.", 401)
        try {
            val payload = JSONObject().put("is_pinned", pinned)
            val (code, resBody) = request(
                "PATCH",
                "/rest/v1/forum_posts?id=eq.${encode(postId)}",
                token,
                payload,
                prefer = "return=representation"
            )
            if (code !in 200..299) {
                return@withContext ForumResult.Error(formatError(code, resBody, "Failed to update pin status"), code)
            }
            val arr = runCatching { JSONArray(resBody.ifBlank { "[]" }) }.getOrNull()
            if ((arr?.length() ?: 0) == 0) {
                return@withContext ForumResult.Error("Pin update was blocked by database permissions.", 403)
            }
            ForumResult.Success(pinned)
        } catch (e: Throwable) {
            ForumResult.Error(e.message ?: "Network error while updating pin status.")
        }
    }

    suspend fun deletePost(postId: String, accessToken: String?): ForumResult<Unit> =
        withContext(Dispatchers.IO) {
            val token = resolveSessionToken(accessToken)
                ?: return@withContext ForumResult.Error("Please sign in to delete this topic.", 401)
            try {
                val (code, resBody) = request(
                    "DELETE",
                    "/rest/v1/forum_posts?id=eq.${encode(postId)}",
                    token,
                    prefer = "return=representation"
                )
                if (code !in 200..299) {
                    return@withContext ForumResult.Error(formatError(code, resBody, "Failed to delete topic"), code)
                }
                ForumResult.Success(Unit)
            } catch (e: Throwable) {
                ForumResult.Error(e.message ?: "Network error while deleting topic.")
            }
        }

    suspend fun fetchReplies(postId: String, accessToken: String?): ForumResult<List<ForumReply>> =
        withContext(Dispatchers.IO) {
            val token = resolveSessionToken(accessToken)
                ?: return@withContext ForumResult.Error("Please sign in to read replies.", 401)
            try {
                val (code, resBody) = request(
                    "GET",
                    "/rest/v1/forum_replies?post_id=eq.${encode(postId)}&select=*&order=created_at.asc",
                    token
                )
                if (code !in 200..299) {
                    return@withContext ForumResult.Error(formatError(code, resBody, "Failed to load replies"), code)
                }
                val arr = runCatching { JSONArray(resBody.ifBlank { "[]" }) }.getOrNull()
                    ?: return@withContext ForumResult.Error("Invalid response format from forum_replies.")
                val list = mutableListOf<ForumReply>()
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { list.add(parseReply(it)) }
                }
                ForumResult.Success(list)
            } catch (e: Throwable) {
                ForumResult.Error(e.message ?: "Network error while loading replies.")
            }
        }

    suspend fun createReply(
        postId: String,
        body: String,
        currentUserId: String,
        accessToken: String?
    ): ForumResult<ForumReply> = withContext(Dispatchers.IO) {
        val token = resolveSessionToken(accessToken)
            ?: return@withContext ForumResult.Error("Please sign in to reply.", 401)
        try {
            // Never send author_name — database sets the author!
            val payload = JSONObject()
                .put("post_id", postId)
                .put("body", body)

            var (code, resBody) = request(
                "POST",
                "/rest/v1/forum_replies",
                token,
                payload,
                prefer = "return=representation"
            )
            val missingCol = extractNotNullColumn(resBody)
            if (code == 400 && (missingCol == "user_id" || missingCol == "author_id") && currentUserId.isNotBlank()) {
                payload.put(missingCol, currentUserId)
                val retry = request(
                    "POST",
                    "/rest/v1/forum_replies",
                    token,
                    payload,
                    prefer = "return=representation"
                )
                code = retry.first
                resBody = retry.second
            }
            if (code !in 200..299) {
                return@withContext ForumResult.Error(formatError(code, resBody, "Failed to send reply"), code)
            }
            val arr = runCatching { JSONArray(resBody.ifBlank { "[]" }) }.getOrNull()
            val row = arr?.optJSONObject(0) ?: return@withContext ForumResult.Error("Reply saved but no row returned.")
            ForumResult.Success(parseReply(row))
        } catch (e: Throwable) {
            ForumResult.Error(e.message ?: "Network error while sending reply.")
        }
    }

    suspend fun updateReply(
        replyId: String,
        body: String,
        accessToken: String?
    ): ForumResult<ForumReply> = withContext(Dispatchers.IO) {
        val token = resolveSessionToken(accessToken)
            ?: return@withContext ForumResult.Error("Please sign in to edit this reply.", 401)
        try {
            // Never send author_name
            val payload = JSONObject().put("body", body)
            val (code, resBody) = request(
                "PATCH",
                "/rest/v1/forum_replies?id=eq.${encode(replyId)}",
                token,
                payload,
                prefer = "return=representation"
            )
            if (code !in 200..299) {
                return@withContext ForumResult.Error(formatError(code, resBody, "Failed to update reply"), code)
            }
            val arr = runCatching { JSONArray(resBody.ifBlank { "[]" }) }.getOrNull()
            val row = arr?.optJSONObject(0)
                ?: return@withContext ForumResult.Error("Reply was not updated. Check your permissions.", 403)
            ForumResult.Success(parseReply(row))
        } catch (e: Throwable) {
            ForumResult.Error(e.message ?: "Network error while updating reply.")
        }
    }

    suspend fun deleteReply(replyId: String, accessToken: String?): ForumResult<Unit> =
        withContext(Dispatchers.IO) {
            val token = resolveSessionToken(accessToken)
                ?: return@withContext ForumResult.Error("Please sign in to delete this reply.", 401)
            try {
                val (code, resBody) = request(
                    "DELETE",
                    "/rest/v1/forum_replies?id=eq.${encode(replyId)}",
                    token,
                    prefer = "return=representation"
                )
                if (code !in 200..299) {
                    return@withContext ForumResult.Error(formatError(code, resBody, "Failed to delete reply"), code)
                }
                ForumResult.Success(Unit)
            } catch (e: Throwable) {
                ForumResult.Error(e.message ?: "Network error while deleting reply.")
            }
        }

    suspend fun toggleLike(
        postId: String,
        currentlyLiked: Boolean,
        currentUserId: String,
        accessToken: String?
    ): ForumResult<Boolean> = withContext(Dispatchers.IO) {
        val token = resolveSessionToken(accessToken)
            ?: return@withContext ForumResult.Error("Please sign in to like posts.", 401)
        try {
            if (currentlyLiked) {
                val (code, resBody) = request(
                    "DELETE",
                    "/rest/v1/forum_likes?post_id=eq.${encode(postId)}&user_id=eq.${encode(currentUserId)}",
                    token
                )
                if (code in 200..299) ForumResult.Success(false)
                else ForumResult.Error(formatError(code, resBody, "Failed to remove like"), code)
            } else {
                val payload = JSONObject()
                    .put("post_id", postId)
                    .put("user_id", currentUserId)
                val (code, resBody) = request(
                    "POST",
                    "/rest/v1/forum_likes",
                    token,
                    payload,
                    prefer = "return=minimal"
                )
                if (code in 200..299 || code == 409 || resBody.contains("23505")) {
                    ForumResult.Success(true)
                } else {
                    ForumResult.Error(formatError(code, resBody, "Failed to like post"), code)
                }
            }
        } catch (e: Throwable) {
            ForumResult.Error(e.message ?: "Network error while updating like.")
        }
    }

    suspend fun submitReport(
        targetType: String,
        targetId: String,
        reason: String,
        currentUserId: String,
        accessToken: String?
    ): ForumResult<Unit> = withContext(Dispatchers.IO) {
        val token = resolveSessionToken(accessToken)
            ?: return@withContext ForumResult.Error("Please sign in to submit a report.", 401)
        try {
            val payload = JSONObject()
                .put("target_type", targetType)
                .put("target_id", targetId)
                .put("reason", reason.trim())
            var (code, resBody) = request(
                "POST",
                "/rest/v1/forum_reports",
                token,
                payload,
                prefer = "return=minimal"
            )
            val missingCol = extractNotNullColumn(resBody)
            if (code == 400 && (missingCol == "reporter_id" || missingCol == "user_id") && currentUserId.isNotBlank()) {
                payload.put(missingCol, currentUserId)
                val retry = request(
                    "POST",
                    "/rest/v1/forum_reports",
                    token,
                    payload,
                    prefer = "return=minimal"
                )
                code = retry.first
                resBody = retry.second
            }
            if (code in 200..299) {
                ForumResult.Success(Unit)
            } else {
                ForumResult.Error(formatError(code, resBody, "Failed to submit report"), code)
            }
        } catch (e: Throwable) {
            ForumResult.Error(e.message ?: "Network error while submitting report.")
        }
    }

    suspend fun fetchReports(accessToken: String?): ForumResult<List<ForumReport>> =
        withContext(Dispatchers.IO) {
            val token = resolveSessionToken(accessToken)
                ?: return@withContext ForumResult.Error("Please sign in as an admin.", 401)
            try {
                val (code, resBody) = request(
                    "GET",
                    "/rest/v1/forum_reports?select=*&order=created_at.desc",
                    token
                )
                if (code !in 200..299) {
                    return@withContext ForumResult.Error(formatError(code, resBody, "Failed to load reports"), code)
                }
                val arr = runCatching { JSONArray(resBody.ifBlank { "[]" }) }.getOrNull()
                    ?: return@withContext ForumResult.Error("Invalid response format from forum_reports.")
                val list = mutableListOf<ForumReport>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val targetType = obj.optString("target_type").ifBlank {
                        if (obj.optString("reply_id").isNotBlank()) "reply" else "post"
                    }
                    val targetId = obj.optString("target_id")
                        .ifBlank { obj.optString("reply_id") }
                        .ifBlank { obj.optString("post_id") }
                    list.add(
                        ForumReport(
                            id = obj.optString("id"),
                            reporterId = obj.optString("reporter_id").ifBlank { obj.optString("user_id") },
                            targetType = targetType,
                            targetId = targetId,
                            reason = obj.optString("reason"),
                            status = obj.optString("status").ifBlank { "open" },
                            createdAt = obj.optString("created_at")
                        )
                    )
                }
                ForumResult.Success(list)
            } catch (e: Throwable) {
                ForumResult.Error(e.message ?: "Network error while loading reports.")
            }
        }

    suspend fun updateReportStatus(
        reportId: String,
        status: String,
        accessToken: String?
    ): ForumResult<Unit> = withContext(Dispatchers.IO) {
        val token = resolveSessionToken(accessToken)
            ?: return@withContext ForumResult.Error("Please sign in as an admin.", 401)
        try {
            val payload = JSONObject().put("status", status)
            val (code, resBody) = request(
                "PATCH",
                "/rest/v1/forum_reports?id=eq.${encode(reportId)}",
                token,
                payload,
                prefer = "return=representation"
            )
            if (code !in 200..299) {
                return@withContext ForumResult.Error(formatError(code, resBody, "Failed to update report status"), code)
            }
            ForumResult.Success(Unit)
        } catch (e: Throwable) {
            ForumResult.Error(e.message ?: "Network error while updating report status.")
        }
    }
}
