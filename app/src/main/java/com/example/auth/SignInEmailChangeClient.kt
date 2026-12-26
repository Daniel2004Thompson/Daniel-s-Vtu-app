package com.example.auth

import com.example.util.JwtUtils
import com.example.util.SecurityVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Isolated in-memory client for the Sign In "Change Email?" flow.
 *
 * Strictly separate from the app's login state:
 * - Uses its own OkHttp interceptor that routes through `swift-processor` WITHOUT
 *   reading or writing `SupabaseProvider.activeUserAccessToken` or any persistent storage.
 * - Never calls the app's Sign In function, never sends a sign-in OTP, never opens the dashboard,
 *   and never updates `public.users.email`.
 */
object SignInEmailChangeClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    data class TempEmailChangeSession(
        val accessToken: String,
        val refreshToken: String,
        val currentEmail: String,
        val newEmail: String
    )

    sealed class Result<out T> {
        data class Success<T>(val data: T) : Result<T>()
        data class Error(val message: String) : Result<Nothing>()
    }

    data class DualVerifyOutcome(
        val currentVerified: Boolean,
        val newVerified: Boolean,
        val updatedSession: TempEmailChangeSession?,
        val confirmedAuthEmail: String?,
        val errorMessage: String? = null
    )

    private val isolatedGatewayInterceptor = Interceptor { chain ->
        val original = chain.request()
        val url = original.url
        val projectHost = SecurityVault.supabaseUrl()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
            .trim()

        if (!url.host.equals(projectHost, ignoreCase = true)) {
            return@Interceptor chain.proceed(original)
        }

        val gatewayPath = "/functions/v1/${SecurityVault.GATEWAY_FUNCTION_NAME}"
        val encodedPath = url.encodedPath
        val builder = original.newBuilder()

        val effectiveTargetPath = if (!encodedPath.startsWith(gatewayPath)) {
            val encodedQuery = url.encodedQuery
            val targetPath = if (!encodedQuery.isNullOrBlank()) {
                "$encodedPath?$encodedQuery"
            } else {
                encodedPath
            }
            val gatewayHttpUrl = url.newBuilder()
                .encodedPath(gatewayPath)
                .encodedQuery(null)
                .build()
            builder.url(gatewayHttpUrl)
            builder.header("x-target-path", targetPath)
            targetPath
        } else {
            original.header("x-target-path")?.trim().orEmpty().ifBlank { encodedPath }
        }

        val existingApiKey = original.header("apikey")?.trim().orEmpty()
        if (existingApiKey.isEmpty() || existingApiKey.equals(SecurityVault.GATEWAY_MANAGED_KEY_PLACEHOLDER, ignoreCase = true)) {
            builder.removeHeader("apikey")
        }

        val targetLower = effectiveTargetPath.lowercase()
        val isPublicAuthEndpoint =
            targetLower.startsWith("/auth/v1/token") ||
                targetLower.startsWith("/auth/v1/verify")

        if (isPublicAuthEndpoint) {
            builder.removeHeader("Authorization")
        } else {
            val explicitAuth = original.header("Authorization")?.trim().orEmpty()
            val rawToken = explicitAuth.removePrefix("Bearer ").removePrefix("bearer ").trim()
            if (rawToken.startsWith("ey") && !JwtUtils.isExpired(rawToken, bufferSeconds = 5)) {
                builder.header("Authorization", "Bearer $rawToken")
            } else {
                builder.removeHeader("Authorization")
            }
        }

        chain.proceed(builder.build())
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(isolatedGatewayInterceptor)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private fun baseUrl(): String = SecurityVault.supabaseUrl().trimEnd('/')

    private fun anonKey(): String = SecurityVault.supabaseAnonKey()

    private fun Request.Builder.withAnonKeyIfConfigured(): Request.Builder {
        val key = anonKey()
        if (key.isNotBlank() && !key.equals(SecurityVault.GATEWAY_MANAGED_KEY_PLACEHOLDER, ignoreCase = true)) {
            header("apikey", key)
        }
        return this
    }

    /**
     * Step 1a: Call Supabase password sign-in directly to obtain a temporary in-memory session.
     */
    suspend fun signInTempSession(
        currentEmail: String,
        password: String,
        newEmail: String
    ): Result<TempEmailChangeSession> = withContext(Dispatchers.IO) {
        val cleanCurrent = currentEmail.trim()
        val cleanNew = newEmail.trim()
        try {
            val body = JSONObject().apply {
                put("email", cleanCurrent)
                put("password", password)
            }
            val request = Request.Builder()
                .url("${baseUrl()}/auth/v1/token?grant_type=password")
                .withAnonKeyIfConfigured()
                .header("Content-Type", "application/json")
                .post(body.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.Error(
                        parseAuthError(
                            statusCode = response.code,
                            rawBody = raw,
                            context = ErrorContext.PASSWORD_SIGN_IN
                        )
                    )
                }
                val json = JSONObject(raw)
                val accessToken = json.optString("access_token", "").trim()
                val refreshToken = json.optString("refresh_token", "").trim()
                if (accessToken.isBlank()) {
                    return@withContext Result.Error("Could not start a temporary verification session. Please try again.")
                }
                Result.Success(
                    TempEmailChangeSession(
                        accessToken = accessToken,
                        refreshToken = refreshToken,
                        currentEmail = cleanCurrent,
                        newEmail = cleanNew
                    )
                )
            }
        } catch (_: Exception) {
            Result.Error("Network connection bad. Please check your internet connection and try again.")
        }
    }

    /**
     * Step 1b (and Resend): Request the email change on the temporary session (`PUT /auth/v1/user`).
     * Does NOT touch `public.users.email`.
     */
    suspend fun requestEmailChange(
        session: TempEmailChangeSession,
        newEmail: String = session.newEmail
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanNew = newEmail.trim()
        try {
            val body = JSONObject().apply {
                put("email", cleanNew)
            }
            val request = Request.Builder()
                .url("${baseUrl()}/auth/v1/user")
                .withAnonKeyIfConfigured()
                .header("Authorization", "Bearer ${session.accessToken}")
                .header("Content-Type", "application/json")
                .put(body.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.Error(
                        parseAuthError(
                            statusCode = response.code,
                            rawBody = raw,
                            context = ErrorContext.REQUEST_EMAIL_CHANGE
                        )
                    )
                }
                Result.Success(Unit)
            }
        } catch (_: Exception) {
            Result.Error("Network connection bad. Please check your internet connection and try again.")
        }
    }

    private data class SingleVerifyResult(
        val ok: Boolean,
        val accessToken: String? = null,
        val refreshToken: String? = null,
        val userEmail: String? = null,
        val errorMessage: String? = null
    )

    private fun verifyEmailChangeOtpBlocking(email: String, code: String): SingleVerifyResult {
        return try {
            val body = JSONObject().apply {
                put("type", "email_change")
                put("email", email.trim())
                put("token", code.trim())
            }
            val request = Request.Builder()
                .url("${baseUrl()}/auth/v1/verify")
                .withAnonKeyIfConfigured()
                .header("Content-Type", "application/json")
                .post(body.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return SingleVerifyResult(
                        ok = false,
                        errorMessage = parseAuthError(
                            statusCode = response.code,
                            rawBody = raw,
                            context = ErrorContext.VERIFY_OTP,
                            targetEmail = email.trim()
                        )
                    )
                }
                val json = if (raw.isNotBlank()) runCatching { JSONObject(raw) }.getOrNull() else null
                val newAccess = json?.optString("access_token", "")?.trim()?.takeIf { it.isNotBlank() }
                val newRefresh = json?.optString("refresh_token", "")?.trim()?.takeIf { it.isNotBlank() }
                val userObj = json?.optJSONObject("user") ?: json
                val userEmail = userObj?.optString("email", "")?.trim()?.takeIf {
                    it.isNotBlank() && !it.equals("null", ignoreCase = true)
                }
                SingleVerifyResult(
                    ok = true,
                    accessToken = newAccess,
                    refreshToken = newRefresh,
                    userEmail = userEmail
                )
            }
        } catch (_: Exception) {
            SingleVerifyResult(
                ok = false,
                errorMessage = "Network connection bad while verifying code for ${email.trim()}. Please try again."
            )
        }
    }

    /**
     * Step 2: Verify both codes using `type = "email_change"` and the email that received each code,
     * then confirm the auth user's actual email via `GET /auth/v1/user`.
     */
    suspend fun verifyBothCodes(
        session: TempEmailChangeSession,
        currentCode: String,
        newCode: String,
        alreadyVerifiedCurrent: Boolean,
        alreadyVerifiedNew: Boolean
    ): DualVerifyOutcome = withContext(Dispatchers.IO) {
        var activeSession = session
        var currentOk = alreadyVerifiedCurrent
        var newOk = alreadyVerifiedNew
        var lastReturnedUserEmail: String? = null

        if (!currentOk) {
            val res = verifyEmailChangeOtpBlocking(activeSession.currentEmail, currentCode)
            if (!res.ok) {
                return@withContext DualVerifyOutcome(
                    currentVerified = false,
                    newVerified = newOk,
                    updatedSession = activeSession,
                    confirmedAuthEmail = null,
                    errorMessage = res.errorMessage
                )
            }
            currentOk = true
            if (res.accessToken != null) {
                activeSession = activeSession.copy(
                    accessToken = res.accessToken,
                    refreshToken = res.refreshToken ?: activeSession.refreshToken
                )
            }
            if (res.userEmail != null) {
                lastReturnedUserEmail = res.userEmail
            }
        }

        if (!newOk) {
            val res = verifyEmailChangeOtpBlocking(activeSession.newEmail, newCode)
            if (!res.ok) {
                return@withContext DualVerifyOutcome(
                    currentVerified = currentOk,
                    newVerified = false,
                    updatedSession = activeSession,
                    confirmedAuthEmail = null,
                    errorMessage = res.errorMessage
                )
            }
            newOk = true
            if (res.accessToken != null) {
                activeSession = activeSession.copy(
                    accessToken = res.accessToken,
                    refreshToken = res.refreshToken ?: activeSession.refreshToken
                )
            }
            if (res.userEmail != null) {
                lastReturnedUserEmail = res.userEmail
            }
        }

        val serverEmail = fetchAuthUserEmailBlocking(activeSession.accessToken) ?: lastReturnedUserEmail
        val matchesNewEmail = serverEmail?.trim().equals(activeSession.newEmail.trim(), ignoreCase = true)

        DualVerifyOutcome(
            currentVerified = currentOk,
            newVerified = newOk,
            updatedSession = activeSession,
            confirmedAuthEmail = serverEmail,
            errorMessage = if (matchesNewEmail) {
                null
            } else {
                "Your verification codes were accepted, but your account email has not updated to ${activeSession.newEmail} yet. Please confirm both codes or resend."
            }
        )
    }

    private fun fetchAuthUserEmailBlocking(accessToken: String): String? {
        if (accessToken.isBlank()) return null
        return try {
            val request = Request.Builder()
                .url("${baseUrl()}/auth/v1/user")
                .withAnonKeyIfConfigured()
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val raw = response.body?.string().orEmpty()
                val json = JSONObject(raw)
                val email = json.optString("email", "").trim()
                email.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Sign out ONLY the temporary session using local scope (`POST /auth/v1/logout?scope=local`).
     * Never signs out any other session or modifies the app's stored login state.
     */
    suspend fun signOutTempSessionLocal(accessToken: String?) = withContext(Dispatchers.IO) {
        if (accessToken.isNullOrBlank()) return@withContext
        try {
            val request = Request.Builder()
                .url("${baseUrl()}/auth/v1/logout?scope=local")
                .withAnonKeyIfConfigured()
                .header("Authorization", "Bearer $accessToken")
                .header("Content-Type", "application/json")
                .post("{}".toRequestBody(jsonMediaType))
                .build()
            client.newCall(request).execute().close()
        } catch (_: Exception) {
            // Best-effort cleanup for temporary session
        }
    }

    private enum class ErrorContext {
        PASSWORD_SIGN_IN,
        REQUEST_EMAIL_CHANGE,
        VERIFY_OTP
    }

    private fun parseAuthError(
        statusCode: Int,
        rawBody: String,
        context: ErrorContext,
        targetEmail: String = ""
    ): String {
        val rawMsg = runCatching {
            val json = JSONObject(rawBody)
            json.optString("msg")
                .ifBlank { json.optString("error_description") }
                .ifBlank { json.optString("message") }
                .ifBlank { json.optString("error") }
        }.getOrDefault(rawBody).trim()

        val lower = rawMsg.lowercase()

        if (statusCode == 429 ||
            lower.contains("rate limit") ||
            lower.contains("over_email_send_rate_limit") ||
            lower.contains("over_request_rate_limit") ||
            lower.contains("too many requests")
        ) {
            return "Too many attempts. Please wait a minute before trying again."
        }

        if (context == ErrorContext.PASSWORD_SIGN_IN) {
            if (lower.contains("invalid login credentials") ||
                lower.contains("invalid_credentials") ||
                lower.contains("invalid email or password") ||
                statusCode == 400
            ) {
                return "Wrong password or email address. Please check your credentials and try again."
            }
            if (lower.contains("email not confirmed") || lower.contains("not_confirmed")) {
                return "Your current email address has not been confirmed yet."
            }
        }

        if (context == ErrorContext.REQUEST_EMAIL_CHANGE) {
            if (lower.contains("already been registered") ||
                lower.contains("already registered") ||
                lower.contains("already exists") ||
                lower.contains("email_exists") ||
                lower.contains("already in use") ||
                lower.contains("duplicate") ||
                statusCode == 422
            ) {
                return "This new email address is already in use by another account."
            }
            if (statusCode == 401 || lower.contains("jwt") || lower.contains("session")) {
                return "Your temporary verification session expired. Please go back and try again."
            }
        }

        if (context == ErrorContext.VERIFY_OTP) {
            val emailLabel = if (targetEmail.isNotBlank()) " for $targetEmail" else ""
            if (lower.contains("expired") || lower.contains("otp_expired")) {
                return "The verification code$emailLabel has expired. Please tap Resend Codes and try again."
            }
            if (lower.contains("invalid") ||
                lower.contains("token") ||
                lower.contains("otp") ||
                statusCode == 400 ||
                statusCode == 401 ||
                statusCode == 403
            ) {
                return "Wrong or expired verification code$emailLabel. Please check the code and try again."
            }
        }

        if (rawMsg.isNotBlank() && rawMsg.length < 140 && !rawMsg.contains("bearer", ignoreCase = true)) {
            return rawMsg
        }
        return "Could not complete request right now. Please check your connection and try again."
    }
}
