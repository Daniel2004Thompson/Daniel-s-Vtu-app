package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.rotate
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.HeadsetMic
import com.example.ui.components.ContactSupportCard
import com.example.ui.components.ContactSupportDialog
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.TransactionEntity
import com.example.data.model.InAppNotification
import com.example.data.model.SupabaseUser
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.VtuCyan
import com.example.ui.theme.VtuGoldAccent
import com.example.ui.theme.VtuGreenDark
import com.example.ui.theme.VtuGreenPrimary
import com.example.ui.theme.VtuGreenSecondary
import com.example.ui.theme.VtuNavyCard
import com.example.ui.theme.VtuNavyPrimary
import com.example.ui.theme.VtuNavySurface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vtu.app.wallet.WalletViewModel
import com.example.auth.SupabaseInstance
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest

@Composable
fun HomeScreen(
    walletBalance: Double,
    cashbackBalance: Double,
    isBiometricEnabled: Boolean,
    notifications: List<InAppNotification>,
    recentTransactions: List<TransactionEntity>,
    currentUser: SupabaseUser? = null,
    onNavigateToAirtime: () -> Unit,
    onNavigateToData: () -> Unit,
    onNavigateToBills: (String) -> Unit,
    onNavigateToTransactions: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onNavigateToProfile: () -> Unit = {},
    onNavigateToDynamicAccount: () -> Unit = {},
    onNavigateToDevelopersForum: () -> Unit = {},
    onNavigateToCommunityForum: () -> Unit = {},
    onOpenFundWallet: () -> Unit = {},
    onSelectTransactionReceipt: (TransactionEntity) -> Unit = {},
    onDeleteTransactionReceipt: ((TransactionEntity) -> Unit)? = null,
    walletViewModel: WalletViewModel = viewModel(),
    onUpdateWalletBalance: ((Double) -> Unit)? = null,
    onUserPhoneFetched: ((String, String?) -> Unit)? = null,
    onRefreshRemoteProfile: (() -> Unit)? = null
) {
    var isBalanceVisible by remember { mutableStateOf(true) }
    val unreadCount = notifications.count { !it.isRead }

    var showSupportDialog by remember { mutableStateOf(false) }
    var selectedReceiptTransaction by remember { mutableStateOf<TransactionEntity?>(null) }
    var isRealtimeReloading by remember { mutableStateOf(false) }
    val reloadRotation by animateFloatAsState(
        targetValue = if (isRealtimeReloading) 360f else 0f,
        animationSpec = tween(durationMillis = 650),
        label = "reloadRotation"
    )
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    val liveBalance by walletViewModel.walletBalance.collectAsState()

    var liveUserPhone by remember(currentUser?.id, currentUser?.phone) {
        mutableStateOf(
            com.example.data.repository.VtuRepository.sanitizeRealPhone(currentUser?.phone)
        )
    }
    var liveUserFullName by remember(currentUser?.id, currentUser?.fullName, currentUser?.email) {
        mutableStateOf(
            com.example.data.repository.VtuRepository.sanitizeFullName(currentUser?.fullName, currentUser?.email)
        )
    }

    LaunchedEffect(currentUser?.id, currentUser?.email) {
        onRefreshRemoteProfile?.invoke()
        val supabase = SupabaseInstance.client
        val authUser = try { supabase?.auth?.currentUserOrNull() } catch (_: Throwable) { null }
        val userId = authUser?.id
            ?: currentUser?.id?.takeIf { it.isNotBlank() && it != "usr_guest" && it != "usr_default" }
        val activeEmail = (currentUser?.email ?: authUser?.email)?.trim().orEmpty()
        val isValidUuid = !userId.isNullOrBlank() && userId.length == 36 && userId.count { it == '-' } == 4

        if (!userId.isNullOrBlank() && isValidUuid) {
            com.vtu.app.wallet.SharedWalletObserver.ensureGatewayRealtimePolling(userId, activeEmail)
            walletViewModel.loadInitialBalance(userId)
            walletViewModel.subscribeToWalletBalance(userId) { newBalance ->
                onUpdateWalletBalance?.invoke(newBalance)
            }
        } else {
            walletViewModel.resetState()
            liveUserPhone = null
            liveUserFullName = ""
            return@LaunchedEffect
        }

        if (supabase != null) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    val authMetaName = try {
                        (authUser?.userMetadata?.get("fullname") ?: authUser?.userMetadata?.get("full_name"))?.let {
                            (it as? kotlinx.serialization.json.JsonPrimitive)?.content ?: it.toString().trim('"')
                        }?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                    } catch (_: Throwable) { null }

                    var data = try {
                        supabase.postgrest.from("users").select(
                            io.github.jan.supabase.postgrest.query.Columns.list("id", "email", "wallet_balance", "phone", "transaction_history", "avatar_url")
                        ) {
                            filter { eq("id", userId) }
                            limit(1)
                        }.decodeSingleOrNull<kotlinx.serialization.json.JsonObject>()
                    } catch (_: Throwable) {
                        try {
                            supabase.postgrest.from("users").select(
                                io.github.jan.supabase.postgrest.query.Columns.list("id", "wallet_balance", "phone", "transaction_history")
                            ) {
                                filter { eq("id", userId) }
                                limit(1)
                            }.decodeSingleOrNull<kotlinx.serialization.json.JsonObject>()
                        } catch (_: Throwable) { null }
                    }

                    if (data == null && activeEmail.isNotBlank()) {
                        try {
                            val byEmail = supabase.postgrest.from("users").select(
                                io.github.jan.supabase.postgrest.query.Columns.list("id", "email", "wallet_balance", "phone", "transaction_history", "avatar_url")
                            ) {
                                filter { eq("email", activeEmail) }
                                limit(1)
                            }.decodeSingleOrNull<kotlinx.serialization.json.JsonObject>()
                            if (byEmail != null) {
                                data = byEmail
                            }
                        } catch (_: Throwable) {}
                    }

                    data?.get("wallet_balance")?.let { rawBal ->
                        val parsedBal = try {
                            (rawBal as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()
                                ?: rawBal.toString().trim('"').toDoubleOrNull()
                        } catch (_: Throwable) { null }
                        if (parsedBal != null && parsedBal >= 0.0) {
                            walletViewModel.setWalletBalance(parsedBal)
                            onUpdateWalletBalance?.invoke(parsedBal)
                        }
                    }

                    data?.get("transaction_history")?.let { rawHist ->
                        val histStr = try {
                            (rawHist as? kotlinx.serialization.json.JsonPrimitive)?.content ?: rawHist.toString()
                        } catch (_: Throwable) {
                            rawHist.toString()
                        }
                        com.vtu.app.wallet.SharedWalletObserver.updateTransactionHistory(histStr)
                    }

                    val remoteAvatarUrl = data?.get("avatar_url")?.let {
                        (it as? kotlinx.serialization.json.JsonPrimitive)?.content ?: it.toString().trim('"')
                    }?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                    com.example.ui.components.ProfilePictureStore.syncAvatarFromUsersRow(
                        context = context,
                        userId = userId,
                        email = activeEmail,
                        remoteAvatarUrl = remoteAvatarUrl
                    )

                    val dbPhone = com.example.data.repository.VtuRepository.sanitizeRealPhone(
                        data?.get("phone")?.let {
                            (it as? kotlinx.serialization.json.JsonPrimitive)?.content ?: it.toString().trim('"')
                        }
                    )
                    val dbFullName = com.example.data.repository.VtuRepository.extractUsersTableFullName(data)

                    val resolvedPhone = dbPhone
                    val resolvedName = com.example.data.repository.VtuRepository.sanitizeFullName(
                        dbFullName ?: currentUser?.fullName?.takeIf { it.isNotBlank() } ?: authMetaName,
                        activeEmail
                    )
                    liveUserPhone = resolvedPhone
                    liveUserFullName = resolvedName
                    if (resolvedPhone != null || resolvedName.isNotBlank()) {
                        onUserPhoneFetched?.invoke(resolvedPhone ?: "", resolvedName)
                    }
                } catch (_: Throwable) {}
            }
        }
    }

    LaunchedEffect(liveBalance) {
        liveBalance?.let { bigDec ->
            onUpdateWalletBalance?.invoke(bigDec.toDouble())
        }
    }

    val displayBalance = liveBalance?.toDouble() ?: walletBalance
    val displayPhone = liveUserPhone ?: com.example.data.repository.VtuRepository.sanitizeRealPhone(currentUser?.phone)
    val detectedProvider = com.example.data.model.NetworkProvider.detectFromPhone(displayPhone ?: "")
    val detectedProviderName = com.example.data.model.NetworkProvider.detectProviderName(displayPhone)

    val displayFullName = com.example.data.repository.VtuRepository.sanitizeFullName(
        liveUserFullName.takeIf { it.isNotBlank() } ?: currentUser?.fullName,
        currentUser?.email
    )
    val initials = displayFullName.split(" ")
        .filter { it.isNotBlank() }
        .mapNotNull { it.firstOrNull()?.toString() }
        .take(2)
        .joinToString("")
        .ifEmpty { "U" }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_screen"),
        contentPadding = PaddingValues(bottom = 100.dp)
    ) {
        // Top Bar Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { onNavigateToProfile() }
                ) {
                    com.example.ui.components.UserProfileAvatar(
                        initials = initials,
                        userEmail = currentUser?.email,
                        size = 46.dp,
                        fontSize = 17.sp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (displayFullName.isNotBlank()) "Hello, $displayFullName" else "Hello",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (isBiometricEnabled) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Default.Fingerprint,
                                    contentDescription = "Biometric Secured",
                                    tint = VtuGreenPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        if (!displayPhone.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (detectedProvider != null) {
                                    com.example.ui.components.NetworkLogoIcon(
                                        provider = detectedProvider,
                                        size = 18.dp,
                                        isCircular = true
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                }
                                Text(
                                    text = displayPhone,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("dashboard_user_phone")
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    color = detectedProvider?.brandColor ?: MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        if (detectedProvider != null) {
                                            com.example.ui.components.NetworkLogoIcon(
                                                provider = detectedProvider,
                                                size = 22.dp,
                                                isCircular = true
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                        }
                                        Text(
                                            text = detectedProviderName,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = detectedProvider?.textColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.testTag("dashboard_user_provider")
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "VTU & Utility Services",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (unreadCount > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onNavigateToNotifications,
                            modifier = Modifier.testTag("notifications_icon_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    Badge(containerColor = VtuGoldAccent) {
                                        Text(unreadCount.toString(), color = Color.Black, fontWeight = FontWeight.Bold)
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = "Notifications",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Hero Wallet Balance Card (AFTER Design)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .testTag("wallet_balance_card"),
                    shape = RoundedCornerShape(26.dp),
                    border = BorderStroke(
                        width = 1.4.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF38D399).copy(alpha = 0.7f),
                                Color(0xFF289672).copy(alpha = 0.5f),
                                Color(0xFF38D399).copy(alpha = 0.65f)
                            )
                        )
                    ),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0B2434)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xFF0B2235),
                                        Color(0xFF0E3C39),
                                        Color(0xFF14644A)
                                    )
                                )
                            )
                    ) {
                        // Soft concentric signal rings + lightning bolt watermark on right side
                        Canvas(
                            modifier = Modifier.matchParentSize()
                        ) {
                            val center = Offset(x = size.width * 0.74f, y = size.height * 0.43f)
                            val ringRadii = listOf(
                                38.dp.toPx(),
                                62.dp.toPx(),
                                88.dp.toPx(),
                                116.dp.toPx()
                            )
                            val ringAlphas = listOf(0.22f, 0.15f, 0.11f, 0.08f)

                            // Inner dark circle backdrop
                            drawCircle(
                                color = Color(0xFF082A23).copy(alpha = 0.38f),
                                radius = ringRadii[0],
                                center = center
                            )

                            ringRadii.forEachIndexed { index, radius ->
                                drawCircle(
                                    color = Color(0xFF4ADE80).copy(alpha = ringAlphas[index]),
                                    radius = radius,
                                    center = center,
                                    style = Stroke(width = 1.6.dp.toPx())
                                )
                            }

                            // Lightning bolt inside innermost ring
                            val boltW = 24.dp.toPx()
                            val boltH = 44.dp.toPx()
                            val boltPath = Path().apply {
                                moveTo(center.x + boltW * 0.14f, center.y - boltH * 0.50f)
                                lineTo(center.x - boltW * 0.45f, center.y + boltH * 0.04f)
                                lineTo(center.x - boltW * 0.02f, center.y + boltH * 0.04f)
                                lineTo(center.x - boltW * 0.18f, center.y + boltH * 0.50f)
                                lineTo(center.x + boltW * 0.45f, center.y - boltH * 0.06f)
                                lineTo(center.x + boltW * 0.04f, center.y - boltH * 0.06f)
                                close()
                            }
                            drawPath(
                                path = boltPath,
                                color = Color(0xFF4ADE80).copy(alpha = 0.24f)
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 18.dp)
                        ) {
                            // Top Row: Wallet Badge + Available Balance + Eye + Refresh | Bonus Pill
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    // Green rounded-square wallet icon badge
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF22C57B)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Wallet,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Available Balance",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.sp
                                        ),
                                        color = Color(0xFFD5E6E1),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                    IconButton(
                                        onClick = { isBalanceVisible = !isBalanceVisible },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isBalanceVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                            contentDescription = "Toggle Balance",
                                            tint = Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (!isRealtimeReloading) {
                                                isRealtimeReloading = true
                                                coroutineScope.launch {
                                                    onRefreshRemoteProfile?.invoke()
                                                    val uid = currentUser?.id ?: SupabaseInstance.client?.auth?.currentUserOrNull()?.id
                                                    walletViewModel.refreshWalletRealtime(uid) { newBal ->
                                                        Toast.makeText(context, "Balance refreshed: ₦%,.2f".format(newBal), Toast.LENGTH_SHORT).show()
                                                    }
                                                    kotlinx.coroutines.delay(700)
                                                    isRealtimeReloading = false
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .size(24.dp)
                                            .testTag("balance_card_reload_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = "Realtime Balance Reload",
                                            tint = if (isRealtimeReloading) VtuGreenSecondary else Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier
                                                .size(16.dp)
                                                .rotate(reloadRotation)
                                        )
                                    }
                                }

                                // Bonus Pill
                                val bonusText = if (cashbackBalance <= 0.0) {
                                    "Bonus:0.0"
                                } else if (cashbackBalance % 1.0 == 0.0) {
                                    "Bonus:%.1f".format(cashbackBalance)
                                } else {
                                    "Bonus:%,.2f".format(cashbackBalance)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(Color(0xFF2B3324).copy(alpha = 0.9f))
                                        .border(
                                            width = 1.dp,
                                            color = Color(0xFF8C6D2D).copy(alpha = 0.7f),
                                            shape = RoundedCornerShape(50)
                                        )
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = bonusText,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                        color = Color(0xFFF6B93B),
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Main Balance Text
                            Text(
                                text = if (isBalanceVisible) "₦%,.2f".format(displayBalance) else "₦ • • • • • •",
                                style = MaterialTheme.typography.headlineLarge.copy(
                                    fontSize = 38.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.5).sp
                                ),
                                color = Color.White
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            // Horizontal "Protected" Badge directly below balance
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0xFF104035).copy(alpha = 0.85f))
                                    .border(
                                        width = 1.dp,
                                        color = Color(0xFF2E9E75).copy(alpha = 0.65f),
                                        shape = RoundedCornerShape(50)
                                    )
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                                    .testTag("protected_badge")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VerifiedUser,
                                    contentDescription = null,
                                    tint = Color(0xFF34D889),
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Protected",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = Color(0xFFD1FAE5),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Subtle horizontal divider above action buttons
                            HorizontalDivider(
                                color = Color.White.copy(alpha = 0.10f),
                                thickness = 1.dp
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            // Side-by-side Fund Wallet + Support buttons inside the card
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = onOpenFundWallet,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF189E65),
                                        contentColor = Color.White
                                    ),
                                    border = BorderStroke(1.dp, Color(0xFF38D399).copy(alpha = 0.55f)),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .testTag("fund_wallet_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Fund Wallet",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }

                                OutlinedButton(
                                    onClick = { showSupportDialog = true },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = Color(0xFF134A3E).copy(alpha = 0.65f),
                                        contentColor = Color.White
                                    ),
                                    border = BorderStroke(1.dp, Color(0xFF5EEAD4).copy(alpha = 0.45f)),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .testTag("support_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.HeadsetMic,
                                        contentDescription = "Support",
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Support",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Dedicated Flutterwave Virtual Account Card, Quick Services, and Recent Transactions
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
            val context = LocalContext.current
            val rawVa = currentUser?.virtualAccountNumber?.trim()
            val cleanVa = rawVa?.takeIf {
                !it.equals("null", ignoreCase = true) && !it.equals("nil", ignoreCase = true) && it.filter { c -> c.isDigit() }.length in 10..12
            }
            val isVaVerified = cleanVa != null
            val vaNumber = if (isVaVerified) cleanVa!! else "No permanent account yet. Verify your NIN to create one"
            val rawBank = currentUser?.virtualBankName?.trim()?.takeIf {
                !it.equals("null", ignoreCase = true) && !it.equals("nil", ignoreCase = true) && it.isNotBlank()
            }
            val vaBank = if (isVaVerified) (rawBank ?: "") else "Tap to enter NIN & get permanent account"
            val vaAccountName = if (isVaVerified) {
                com.example.data.repository.VtuRepository.resolveAccountHolderName(
                    rawAccountName = currentUser?.virtualAccountName,
                    fullName = currentUser?.fullName,
                    email = currentUser?.email
                )
            } else ""

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isVaVerified) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f) else Color(0xFFFFF3E0)
                ),
                shape = RoundedCornerShape(14.dp),
                border = if (!isVaVerified) androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFB9129).copy(alpha = 0.6f)) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
                    .clickable { onOpenFundWallet() }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (isVaVerified) Color(0xFFFB9129) else Color(0xFFE65100)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isVaVerified) "FW" else "KYC",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isVaVerified) {
                                    Text(
                                        text = "Permanent Acct: ",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = vaNumber,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (isVaVerified) MaterialTheme.colorScheme.onSurface else Color(0xFFE65100)
                                )
                            }
                            if (vaBank.isNotBlank()) {
                                Text(
                                    text = vaBank,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isVaVerified) Color(0xFFFB9129) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            if (isVaVerified && vaAccountName.isNotBlank()) {
                                Text(
                                    text = "Name: $vaAccountName",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VtuGreenPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    if (isVaVerified) {
                        IconButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("Permanent Account", vaNumber)
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, "Permanent account $vaNumber copied!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy account number",
                                tint = VtuGreenPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else {
                        Button(
                            onClick = { onOpenFundWallet() },
                            modifier = Modifier.height(32.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFFB9129),
                                contentColor = Color.White
                            )
                        ) {
                            Text("Activate", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Dynamic Virtual Account Action (Instant Dedicated Account)
            Spacer(modifier = Modifier.height(10.dp))
            val rawDyn = currentUser?.dynamicAccountNumber?.trim()
            val cleanDyn = rawDyn?.takeIf {
                !it.equals("null", ignoreCase = true) && !it.equals("nil", ignoreCase = true) && it.filter { c -> c.isDigit() }.length in 10..12
            }
            val hasDynamicAcc = cleanDyn != null
            val dynNumber = cleanDyn ?: ""
            val dynBank = currentUser?.dynamicBankName?.takeIf { !it.isNullOrBlank() && !it.equals("null", ignoreCase = true) } ?: ""

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFF00B875).copy(alpha = 0.12f)
                ),
                shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF00B875).copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clickable { onNavigateToDynamicAccount() }
                    .testTag("home_dynamic_account_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF00B875)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = "Dynamic Virtual Account",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        var dynTextScale by remember(dynNumber, hasDynamicAcc) { mutableStateOf(1f) }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = androidx.compose.ui.text.buildAnnotatedString {
                                    if (hasDynamicAcc) {
                                        pushStyle(
                                            androidx.compose.ui.text.SpanStyle(
                                                fontSize = (11.5f * dynTextScale).sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        )
                                        append("Dynamic Acct: ")
                                        pop()
                                        pushStyle(
                                            androidx.compose.ui.text.SpanStyle(
                                                fontSize = (13.5f * dynTextScale).sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        )
                                        append(dynNumber)
                                        pop()
                                    } else {
                                        pushStyle(
                                            androidx.compose.ui.text.SpanStyle(
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        )
                                        append("Create Dynamic Account")
                                        pop()
                                    }
                                },
                                maxLines = 1,
                                softWrap = false,
                                onTextLayout = { layoutResult ->
                                    if (layoutResult.didOverflowWidth && dynTextScale > 0.72f) {
                                        dynTextScale *= 0.9f
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .testTag("home_dynamic_account_number_text")
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Surface(
                                color = Color(0xFF00B875),
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier.testTag("home_dynamic_account_status_badge")
                            ) {
                                Text(
                                    text = if (hasDynamicAcc) "ACTIVE" else "INSTANT",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (hasDynamicAcc) "$dynBank • Direct Bank transfer • Live Auto sync" else "Instant virtual bank account • Direct Bank transfer • Auto sync",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Go to Dynamic Account",
                        tint = Color(0xFF00B875),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Quick Services Grid Section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Text(
                    text = "Quick Services",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ServiceCard(
                        title = "Airtime",
                        subtitle = "Instant 2% Off",
                        icon = Icons.Default.PhoneAndroid,
                        tint = VtuGreenPrimary,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("service_airtime"),
                        onClick = onNavigateToAirtime
                    )
                    ServiceCard(
                        title = "Data Bundles",
                        subtitle = "SME & Corporate",
                        icon = Icons.Default.Wifi,
                        tint = VtuCyan,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("service_data"),
                        onClick = onNavigateToData
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ServiceCard(
                        title = "Electricity",
                        subtitle = "Prepaid Token",
                        icon = Icons.Default.Bolt,
                        tint = VtuGoldAccent,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("service_electricity"),
                        onClick = { onNavigateToBills("ELECTRICITY") }
                    )
                    ServiceCard(
                        title = "Cable TV",
                        subtitle = "DSTV, GOtv",
                        icon = Icons.Default.Tv,
                        tint = Color(0xFFE11D48),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("service_cable_tv"),
                        onClick = { onNavigateToBills("CABLE_TV") }
                    )
                    ServiceCard(
                        title = "Education",
                        subtitle = "WAEC & JAMB",
                        icon = Icons.Default.School,
                        tint = Color(0xFF7C3AED),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("service_education"),
                        onClick = { onNavigateToBills("EDUCATION") }
                    )
                }
            }

            // Recent Transactions Section (directly below the service tiles)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 8.dp)
                    .testTag("recent_transactions_header"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Transactions",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                TextButton(onClick = onNavigateToTransactions) {
                    Text(
                        text = "See All",
                        color = VtuGreenPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = VtuGreenPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            // Recent Transactions List
            if (recentTransactions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 24.dp)
                        .testTag("recent_transactions_empty"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Wallet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No transactions yet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Recharge airtime or buy data to see records here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    recentTransactions.take(20).forEach { tx ->
                        TransactionRowItem(
                            transaction = tx,
                            onClick = {
                                selectedReceiptTransaction = tx
                                onSelectTransactionReceipt(tx)
                            }
                        )
                    }
                }
            }
            }
        }

        // Developer Forum & API Key Banner Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = VtuNavyPrimary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToDevelopersForum() }
                        .testTag("service_developer_api")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(VtuGreenPrimary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Terminal,
                                    contentDescription = "Developer API",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Developer Hub",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        color = VtuGoldAccent,
                                        shape = RoundedCornerShape(4.dp)
                                    ) {
                                        Text(
                                            text = "API KEYS",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.Black,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Generate your secret API key • Webhooks & Docs",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.75f)
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Open Developer Hub",
                            tint = VtuGreenPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToCommunityForum() }
                        .testTag("service_community_forum")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(VtuGreenPrimary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ChatBubbleOutline,
                                    contentDescription = "Community Forum",
                                    tint = VtuGreenPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Community Forum",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "Announcements, integrations & troubleshooting",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Open Community Forum",
                            tint = VtuGreenPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Promotional Banner / Special Offer
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp)),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_vtu_banner),
                            contentDescription = "Promo Banner",
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Zero Transaction Fees",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Enjoy instant biometric authorizations, real-time receipt generation & cashback.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Dedicated Contact Support Card
        item {
            ContactSupportCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            )
        }
    }

    selectedReceiptTransaction?.let { receiptTx ->
        com.example.ui.components.TransactionReceiptDialog(
            transaction = receiptTx,
            onDismiss = { selectedReceiptTransaction = null },
            onDelete = onDeleteTransactionReceipt?.let { deleteHandler ->
                { tx ->
                    deleteHandler(tx)
                    selectedReceiptTransaction = null
                }
            }
        )
    }

    if (showSupportDialog) {
        ContactSupportDialog(onDismiss = { showSupportDialog = false })
    }
}

@Composable
fun ServiceCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = tint,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun TransactionRowItem(
    transaction: TransactionEntity,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val dateStr = remember(transaction.createdAt, transaction.timestamp) {
        com.example.util.TransactionDateFormatter.formatUtcToLagos(
            transaction.createdAt,
            transaction.timestamp
        )
    }

    val isWalletFunding = com.example.data.repository.VtuRepository.isWalletFundingEntity(transaction)
    val cleanProvider = if (isWalletFunding) "" else transaction.provider.trim()
    val cleanService = if (isWalletFunding) "" else transaction.serviceType.replace('_', ' ').trim()
    val displayTitle = if (isWalletFunding) {
        "credit"
    } else {
        transaction.title.trim().ifEmpty {
            when {
                cleanProvider.isNotEmpty() && cleanService.isNotEmpty() -> "$cleanProvider $cleanService"
                cleanProvider.isNotEmpty() -> cleanProvider
                cleanService.isNotEmpty() -> cleanService
                else -> "Transaction"
            }
        }
    }

    val avatarLetter = cleanProvider.firstOrNull()?.uppercaseChar()?.toString()
        ?: displayTitle.trim().firstOrNull()?.uppercaseChar()?.toString()
        ?: "T"

    val cleanRecipient = if (isWalletFunding) "" else transaction.recipient.trim()
    val subtitleText = when {
        cleanRecipient.isNotEmpty() && dateStr.isNotEmpty() -> "$cleanRecipient • $dateStr"
        cleanRecipient.isNotEmpty() -> cleanRecipient
        else -> dateStr
    }

    val isFailedOrRefunded = com.example.data.repository.VtuRepository.isFailedOrRefundedTransaction(
        status = transaction.status,
        title = transaction.title,
        service = transaction.serviceType
    )
    val normalizedStatus = if (isFailedOrRefunded) {
        "FAILED"
    } else {
        transaction.status.trim().uppercase(Locale.US)
    }
    val statusColor = when (normalizedStatus) {
        "SUCCESSFUL", "SUCCESS", "COMPLETED", "OK" -> StatusSuccess // green
        "PENDING", "PROCESSING", "QUEUED" -> Color(0xFFF59E0B) // amber
        "FAILED", "ERROR", "DECLINED" -> Color(0xFFE53935) // red
        else -> Color(0xFFE53935)
    }
    val displayStatus = when (normalizedStatus) {
        "SUCCESS", "SUCCESSFUL", "COMPLETED", "OK" -> "SUCCESSFUL"
        "PENDING", "PROCESSING", "QUEUED" -> "PENDING"
        "FAILED", "ERROR", "DECLINED" -> "FAILED"
        else -> normalizedStatus.ifEmpty { "PENDING" }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .testTag("tx_item_${transaction.reference}"),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(VtuGreenPrimary.copy(alpha = 0.14f))
                        .testTag("tx_avatar_circle_${transaction.reference}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = avatarLetter,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = VtuGreenPrimary
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (subtitleText.isNotEmpty()) {
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "₦%,.2f".format(Locale.US, transaction.amount),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = displayStatus,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (onDelete != null) {
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Delete transaction",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
