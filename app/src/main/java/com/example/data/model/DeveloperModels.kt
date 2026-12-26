package com.example.data.model

data class UserApiKey(
    val userId: String,
    val userEmail: String,
    val apiKey: String,
    val publicKey: String = "",
    val createdAt: String = "",
    val status: String = "ACTIVE",
    val webhookUrl: String = "",
    val environment: String = "LIVE",
    val callsToday: Int = 0,
    val rateLimitPerMin: Int = 60,
    val keyPrefix: String = "",
    val last4: String = "",
    val isActive: Boolean = true,
    val existsOnServer: Boolean = false,
    val hasLocalKey: Boolean = false
)

