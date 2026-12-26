package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.auth.SignInEmailChangeClient
import com.example.ui.theme.VtuGreenDark
import com.example.ui.theme.VtuGreenPrimary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private enum class SignInEmailChangeStep {
    FORM,
    VERIFY_CODES,
    SUCCESS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignInChangeEmailScreen(
    initialEmail: String = "",
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var step by remember { mutableStateOf(SignInEmailChangeStep.FORM) }
    var currentEmail by remember { mutableStateOf(initialEmail) }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var newEmail by remember { mutableStateOf("") }

    var currentEmailCode by remember { mutableStateOf("") }
    var newEmailCode by remember { mutableStateOf("") }
    var currentEmailCodeVerified by remember { mutableStateOf(false) }
    var newEmailCodeVerified by remember { mutableStateOf(false) }

    // Kept strictly in memory for the duration of this flow only.
    var tempSession by remember { mutableStateOf<SignInEmailChangeClient.TempEmailChangeSession?>(null) }
    var updatedEmailConfirmed by remember { mutableStateOf("") }

    var isLoading by remember { mutableStateOf(false) }
    var isResending by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    val cleanupScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.IO) }

    fun releaseTempSessionLocal(token: String?) {
        tempSession = null
        if (!token.isNullOrBlank()) {
            cleanupScope.launch {
                SignInEmailChangeClient.signOutTempSessionLocal(token)
            }
        }
    }

    val handleExit: () -> Unit = {
        val token = tempSession?.accessToken
        releaseTempSessionLocal(token)
        onNavigateBack()
    }

    DisposableEffect(Unit) {
        onDispose {
            val token = tempSession?.accessToken
            if (!token.isNullOrBlank()) {
                cleanupScope.launch {
                    SignInEmailChangeClient.signOutTempSessionLocal(token)
                }
            }
            tempSession = null
        }
    }

    BackHandler(onBack = handleExit)

    fun submitSendVerificationCodes() {
        focusManager.clearFocus()
        errorMessage = null
        infoMessage = null

        val cleanCurrent = currentEmail.trim()
        val cleanNew = newEmail.trim()

        if (cleanCurrent.isBlank() || !cleanCurrent.contains("@")) {
            errorMessage = "Please enter a valid current email address."
            return
        }
        if (password.isBlank()) {
            errorMessage = "Please enter your password."
            return
        }
        if (cleanNew.isBlank() || !cleanNew.contains("@")) {
            errorMessage = "Please enter a valid new email address."
            return
        }
        if (cleanCurrent.equals(cleanNew, ignoreCase = true)) {
            errorMessage = "New email address must be different from your current email."
            return
        }

        isLoading = true
        scope.launch {
            try {
                // Clean up any previous temp session first
                tempSession?.accessToken?.let { prevToken ->
                    SignInEmailChangeClient.signOutTempSessionLocal(prevToken)
                    tempSession = null
                }

                val signInResult = SignInEmailChangeClient.signInTempSession(
                    currentEmail = cleanCurrent,
                    password = password,
                    newEmail = cleanNew
                )
                if (signInResult is SignInEmailChangeClient.Result.Error) {
                    errorMessage = signInResult.message
                    return@launch
                }
                val session = (signInResult as SignInEmailChangeClient.Result.Success).data
                tempSession = session

                val requestResult = SignInEmailChangeClient.requestEmailChange(session, cleanNew)
                if (requestResult is SignInEmailChangeClient.Result.Error) {
                    val tokenToClose = session.accessToken
                    releaseTempSessionLocal(tokenToClose)
                    errorMessage = requestResult.message
                    return@launch
                }

                currentEmailCode = ""
                newEmailCode = ""
                currentEmailCodeVerified = false
                newEmailCodeVerified = false
                infoMessage = "Verification codes have been sent to $cleanCurrent and $cleanNew."
                step = SignInEmailChangeStep.VERIFY_CODES
            } finally {
                isLoading = false
            }
        }
    }

    fun submitVerifyCodes() {
        focusManager.clearFocus()
        errorMessage = null
        infoMessage = null

        val session = tempSession
        if (session == null) {
            errorMessage = "Your temporary verification session expired. Please try again."
            step = SignInEmailChangeStep.FORM
            return
        }
        if (!currentEmailCodeVerified && currentEmailCode.trim().length < 4) {
            errorMessage = "Please enter the verification code sent to ${session.currentEmail}."
            return
        }
        if (!newEmailCodeVerified && newEmailCode.trim().length < 4) {
            errorMessage = "Please enter the verification code sent to ${session.newEmail}."
            return
        }

        isLoading = true
        scope.launch {
            try {
                val outcome = SignInEmailChangeClient.verifyBothCodes(
                    session = session,
                    currentCode = currentEmailCode.trim(),
                    newCode = newEmailCode.trim(),
                    alreadyVerifiedCurrent = currentEmailCodeVerified,
                    alreadyVerifiedNew = newEmailCodeVerified
                )

                currentEmailCodeVerified = outcome.currentVerified
                newEmailCodeVerified = outcome.newVerified
                val latestSession = outcome.updatedSession ?: session
                tempSession = latestSession

                val confirmedMatches = outcome.confirmedAuthEmail
                    ?.trim()
                    .equals(latestSession.newEmail.trim(), ignoreCase = true)

                if (outcome.currentVerified && outcome.newVerified && confirmedMatches) {
                    updatedEmailConfirmed = outcome.confirmedAuthEmail?.trim().orEmpty()
                    val tokenToClose = latestSession.accessToken
                    tempSession = null
                    SignInEmailChangeClient.signOutTempSessionLocal(tokenToClose)
                    step = SignInEmailChangeStep.SUCCESS
                } else {
                    errorMessage = outcome.errorMessage
                        ?: "Your account email has not changed yet. Please verify both codes or resend."
                }
            } finally {
                isLoading = false
            }
        }
    }

    fun resendCodes() {
        val session = tempSession ?: run {
            errorMessage = "Your temporary verification session expired. Please try again."
            step = SignInEmailChangeStep.FORM
            return
        }
        errorMessage = null
        infoMessage = null
        isResending = true
        scope.launch {
            try {
                val result = SignInEmailChangeClient.requestEmailChange(session, session.newEmail)
                if (result is SignInEmailChangeClient.Result.Error) {
                    errorMessage = result.message
                } else {
                    currentEmailCode = ""
                    newEmailCode = ""
                    currentEmailCodeVerified = false
                    newEmailCodeVerified = false
                    infoMessage = "Fresh verification codes were requested for ${session.currentEmail} and ${session.newEmail}."
                }
            } finally {
                isResending = false
            }
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = "Change Email",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = handleExit,
                        modifier = Modifier.testTag("signin_change_email_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .verticalScroll(scrollState)
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header Badge
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .background(
                            brush = Brush.linearGradient(listOf(VtuGreenPrimary, VtuGreenDark)),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when (step) {
                            SignInEmailChangeStep.FORM -> Icons.Default.Email
                            SignInEmailChangeStep.VERIFY_CODES -> Icons.Default.MarkEmailRead
                            SignInEmailChangeStep.SUCCESS -> Icons.Default.CheckCircle
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = when (step) {
                        SignInEmailChangeStep.FORM -> "Change Your Sign-In Email"
                        SignInEmailChangeStep.VERIFY_CODES -> "Verify Both Email Codes"
                        SignInEmailChangeStep.SUCCESS -> "Email updated"
                    },
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = when (step) {
                        SignInEmailChangeStep.FORM ->
                            "Confirm your current email, password, and new email. You will stay signed out until you sign in again."
                        SignInEmailChangeStep.VERIFY_CODES ->
                            "Enter the verification codes sent to both email addresses below."
                        SignInEmailChangeStep.SUCCESS ->
                            "Your sign-in email has been updated to $updatedEmailConfirmed. You can now sign in with your new email."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(20.dp))

                AnimatedVisibility(visible = errorMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = "Error",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = infoMessage != null && errorMessage == null) {
                    Surface(
                        color = VtuGreenPrimary.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.MarkEmailRead,
                                contentDescription = "Info",
                                tint = VtuGreenPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = infoMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        when (step) {
                            SignInEmailChangeStep.FORM -> {
                                OutlinedTextField(
                                    value = currentEmail,
                                    onValueChange = { currentEmail = it },
                                    label = { Text("Current Email") },
                                    placeholder = { Text("you@example.com") },
                                    leadingIcon = {
                                        Icon(Icons.Default.Email, contentDescription = "Current email")
                                    },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Email,
                                        imeAction = ImeAction.Next
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                    ),
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = VtuGreenPrimary,
                                        focusedLabelColor = VtuGreenPrimary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("signin_change_email_current_input")
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                OutlinedTextField(
                                    value = password,
                                    onValueChange = { password = it },
                                    label = { Text("Password") },
                                    placeholder = { Text("Enter your current password") },
                                    leadingIcon = {
                                        Icon(Icons.Default.Lock, contentDescription = "Password")
                                    },
                                    trailingIcon = {
                                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                            Icon(
                                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                contentDescription = if (passwordVisible) "Hide password" else "Show password"
                                            )
                                        }
                                    },
                                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        imeAction = ImeAction.Next
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                    ),
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = VtuGreenPrimary,
                                        focusedLabelColor = VtuGreenPrimary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("signin_change_email_password_input")
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                OutlinedTextField(
                                    value = newEmail,
                                    onValueChange = { newEmail = it },
                                    label = { Text("New Email") },
                                    placeholder = { Text("new@example.com") },
                                    leadingIcon = {
                                        Icon(Icons.Default.Email, contentDescription = "New email")
                                    },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Email,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = { submitSendVerificationCodes() }
                                    ),
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = VtuGreenPrimary,
                                        focusedLabelColor = VtuGreenPrimary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("signin_change_email_new_input")
                                )

                                Spacer(modifier = Modifier.height(20.dp))

                                Button(
                                    onClick = { submitSendVerificationCodes() },
                                    enabled = !isLoading,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = VtuGreenPrimary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("signin_change_email_send_button")
                                ) {
                                    if (isLoading) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    } else {
                                        Text(
                                            text = "Send Verification Code",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                TextButton(
                                    onClick = handleExit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("signin_change_email_cancel_button")
                                ) {
                                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }

                            SignInEmailChangeStep.VERIFY_CODES -> {
                                val activeCurrentEmail = tempSession?.currentEmail ?: currentEmail.trim()
                                val activeNewEmail = tempSession?.newEmail ?: newEmail.trim()

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Code sent to $activeCurrentEmail",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (currentEmailCodeVerified) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Verified",
                                            tint = VtuGreenPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = currentEmailCode,
                                    onValueChange = { currentEmailCode = it.filter { ch -> ch.isDigit() }.take(8) },
                                    enabled = !currentEmailCodeVerified && !isLoading,
                                    placeholder = { Text("Enter 6-digit code") },
                                    leadingIcon = {
                                        Icon(Icons.Default.Key, contentDescription = "Current email code")
                                    },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Next
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                    ),
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = VtuGreenPrimary,
                                        focusedLabelColor = VtuGreenPrimary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("signin_change_email_current_code_input")
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Code sent to $activeNewEmail",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (newEmailCodeVerified) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Verified",
                                            tint = VtuGreenPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = newEmailCode,
                                    onValueChange = { newEmailCode = it.filter { ch -> ch.isDigit() }.take(8) },
                                    enabled = !newEmailCodeVerified && !isLoading,
                                    placeholder = { Text("Enter 6-digit code") },
                                    leadingIcon = {
                                        Icon(Icons.Default.Key, contentDescription = "New email code")
                                    },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = { submitVerifyCodes() }
                                    ),
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = VtuGreenPrimary,
                                        focusedLabelColor = VtuGreenPrimary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("signin_change_email_new_code_input")
                                )

                                Spacer(modifier = Modifier.height(20.dp))

                                Button(
                                    onClick = { submitVerifyCodes() },
                                    enabled = !isLoading && !isResending,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = VtuGreenPrimary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("signin_change_email_verify_button")
                                ) {
                                    if (isLoading) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    } else {
                                        Text(
                                            text = "Verify & Update Email",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(
                                        onClick = { resendCodes() },
                                        enabled = !isResending && !isLoading,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("signin_change_email_resend_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = "Resend codes",
                                            tint = VtuGreenPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isResending) "Resending..." else "Resend Codes",
                                            color = VtuGreenPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }

                                    TextButton(
                                        onClick = handleExit,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("signin_change_email_cancel_step2_button")
                                    ) {
                                        Text(
                                            text = "Cancel",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            SignInEmailChangeStep.SUCCESS -> {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Email updated",
                                    tint = VtuGreenPrimary,
                                    modifier = Modifier.size(56.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Email updated",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = updatedEmailConfirmed,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = VtuGreenPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(20.dp))
                                OutlinedButton(
                                    onClick = handleExit,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("signin_change_email_done_button")
                                ) {
                                    Text(
                                        text = "Back to Sign In",
                                        fontWeight = FontWeight.Bold,
                                        color = VtuGreenPrimary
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
