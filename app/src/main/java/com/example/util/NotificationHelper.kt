package com.example.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import java.text.NumberFormat
import java.util.Locale

object NotificationHelper {
    const val CHANNEL_ID = "vtu_transactions"
    private const val CHANNEL_NAME = "Purchases & Receipts"
    private const val CHANNEL_DESC =
        "Instant alerts for airtime, data bundles, electricity tokens, cable TV, and exam PIN purchases."

    const val ACCOUNT_CHANNEL_ID = "vtu_account"
    private const val ACCOUNT_CHANNEL_NAME = "Wallet & Security Alerts"
    private const val ACCOUNT_CHANNEL_DESC =
        "Alerts for wallet credits, withdrawals, refunds, virtual accounts, PIN changes, and account updates."

    const val EXTRA_TX_REF = "EXTRA_TX_REF"
    private const val BRAND_GREEN_ARGB = 0xFF00875A.toInt()

    @Volatile
    private var cachedLargeIcon: Bitmap? = null

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val txChannel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = CHANNEL_DESC
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 220, 120, 220)
                setShowBadge(true)
            }

            val accountChannel = NotificationChannel(
                ACCOUNT_CHANNEL_ID,
                ACCOUNT_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = ACCOUNT_CHANNEL_DESC
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 180, 100, 180)
                setShowBadge(true)
            }

            notificationManager.createNotificationChannel(txChannel)
            notificationManager.createNotificationChannel(accountChannel)
        }
    }

    fun hasPostNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun areNotificationsAllowed(context: Context): Boolean {
        return hasPostNotificationPermission(context) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun openAppNotificationSettings(context: Context) {
        try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
            }.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun getLargeIcon(context: Context): Bitmap? {
        cachedLargeIcon?.let { if (!it.isRecycled) return it }
        return try {
            val decoded = BitmapFactory.decodeResource(context.resources, R.drawable.img_vtu_icon)
            cachedLargeIcon = decoded
            decoded
        } catch (_: Exception) {
            null
        }
    }

    private fun buildLaunchIntent(
        context: Context,
        requestCode: Int,
        reference: String? = null
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!reference.isNullOrBlank()) {
                putExtra(EXTRA_TX_REF, reference)
            }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun nextNotificationId(seed: String): Int {
        val hash = seed.hashCode() and 0x7FFFFFFF
        val salt = (System.currentTimeMillis() and 0xFF).toInt()
        return ((hash and 0x7FFFFF00) or salt).coerceAtLeast(1)
    }

    fun showTransactionNotification(
        context: Context,
        title: String,
        message: String,
        reference: String,
        amount: Double? = null,
        token: String? = null
    ) {
        try {
            createNotificationChannel(context)
            if (!areNotificationsAllowed(context)) return

            val formattedAmount = amount?.let {
                val format = NumberFormat.getCurrencyInstance(Locale("en", "NG"))
                format.maximumFractionDigits = 2
                format.format(it)
            }

            val bigText = buildString {
                append(message)
                if (formattedAmount != null) {
                    append("\nAmount: ").append(formattedAmount)
                }
                if (reference.isNotBlank()) {
                    append("\nRef: ").append(reference)
                }
                if (!token.isNullOrBlank()) {
                    append("\n").append(token)
                }
            }

            val pendingIntent = buildLaunchIntent(
                context = context,
                requestCode = reference.hashCode(),
                reference = reference
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(BRAND_GREEN_ARGB)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setDefaults(NotificationCompat.DEFAULT_ALL)

            getLargeIcon(context)?.let { builder.setLargeIcon(it) }

            NotificationManagerCompat.from(context).notify(
                nextNotificationId(reference.ifBlank { title }),
                builder.build()
            )
        } catch (_: SecurityException) {
            // Runtime notification permission not granted
        } catch (_: Exception) {
        }
    }

    fun showActivityNotification(
        context: Context,
        title: String,
        message: String,
        tag: String = title,
        channelId: String = ACCOUNT_CHANNEL_ID
    ) {
        try {
            createNotificationChannel(context)
            if (!areNotificationsAllowed(context)) return

            val pendingIntent = buildLaunchIntent(
                context = context,
                requestCode = tag.hashCode(),
                reference = null
            )

            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(BRAND_GREEN_ARGB)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_EVENT)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setDefaults(NotificationCompat.DEFAULT_ALL)

            getLargeIcon(context)?.let { builder.setLargeIcon(it) }

            NotificationManagerCompat.from(context).notify(
                nextNotificationId(tag),
                builder.build()
            )
        } catch (_: SecurityException) {
            // Runtime notification permission not granted
        } catch (_: Exception) {
        }
    }
}
