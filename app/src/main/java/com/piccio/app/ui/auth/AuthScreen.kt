package com.piccio.app.ui.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piccio.app.R
import com.piccio.app.core.di.AuthUiState
import com.piccio.app.ui.theme.GlassAmbientBackground
import com.piccio.app.ui.theme.PiccioColors
import com.piccio.app.ui.theme.bouncyClick
import com.piccio.app.ui.theme.glassSurface

@Composable
fun AuthScreen(
    authState: AuthUiState,
    onLogin: (username: String, password: String, totpCode: String?, recoveryCode: String?) -> Unit,
    onCancelTotp: () -> Unit,
    onRegister: (username: String, displayName: String, password: String) -> Unit,
) {
    // Show Welcome screen first; skip straight to Credentials if forced logout error is present
    var showCredentials by rememberSaveable { mutableStateOf(!authState.error.isNullOrBlank()) }
    var showPrivacyDialog by remember { mutableStateOf(false) }

    LaunchedEffect(authState.error) {
        if (!authState.error.isNullOrBlank()) {
            showCredentials = true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        GlassAmbientBackground(modifier = Modifier.fillMaxSize())

        AnimatedContent(
            targetState = showCredentials,
            transitionSpec = {
                if (targetState) {
                    (slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(220)) { -it / 4 } + fadeOut(tween(180)))
                } else {
                    (slideInHorizontally(tween(260)) { -it / 3 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(220)) { it / 4 } + fadeOut(tween(180)))
                }
            },
            label = "welcomeToAuth",
            modifier = Modifier.fillMaxSize(),
        ) { inAuthStep ->
            if (!inAuthStep) {
                WelcomeStep(
                    onAgreeAndContinue = { showCredentials = true },
                    onOpenPrivacy = { showPrivacyDialog = true },
                )
            } else {
                CredentialsStep(
                    authState = authState,
                    onBack = { showCredentials = false },
                    onLogin = onLogin,
                    onCancelTotp = onCancelTotp,
                    onRegister = onRegister,
                )
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            containerColor = PiccioColors.DarkCard,
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy & Terms", color = Color.White, fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "Piccio uses end-to-end Signal Protocol encryption. Private keys, chat history, " +
                        "and media keys never leave your device. Queued offline messages and encrypted " +
                        "media are automatically deleted from the server 24 hours after receipt.",
                    color = PiccioColors.DarkTextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text("Got it", color = PiccioColors.IosBlue)
                }
            },
        )
    }
}

@Composable
private fun WelcomeStep(
    onAgreeAndContinue: () -> Unit,
    onOpenPrivacy: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1.15f))

        // Minimal centered Piccio bird emblem
        Box(
            modifier = Modifier
                .size(104.dp)
                .glassSurface(
                    shape = CircleShape,
                    fillColor = Color.White.copy(alpha = 0.06f),
                    borderWidth = 0.8.dp,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_piccio_mark),
                contentDescription = "Piccio",
                modifier = Modifier.size(62.dp),
            )
        }

        Spacer(Modifier.weight(0.85f))

        Text(
            text = "Welcome to Piccio",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            letterSpacing = (-0.5).sp,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(14.dp))

        val termsText = buildAnnotatedString {
            append("Read our ")
            withStyle(SpanStyle(color = PiccioColors.IosBlue, fontWeight = FontWeight.Medium)) {
                append("Privacy Policy")
            }
            append(". Tap \"Agree & continue\" to accept the ")
            withStyle(SpanStyle(color = PiccioColors.IosBlue, fontWeight = FontWeight.Medium)) {
                append("Terms of Service")
            }
            append(".")
        }

        Text(
            text = termsText,
            fontSize = 13.5.sp,
            lineHeight = 20.sp,
            color = PiccioColors.DarkTextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onOpenPrivacy)
                .padding(horizontal = 6.dp, vertical = 4.dp),
        )

        Spacer(Modifier.height(28.dp))

        // Clean minimal iOS primary pill CTA
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .bouncyClick(pressedScale = 0.96f, onClick = onAgreeAndContinue)
                .clip(RoundedCornerShape(14.dp))
                .background(PiccioColors.IosBlue),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Agree & continue",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun CredentialsStep(
    authState: AuthUiState,
    onBack: () -> Unit,
    onLogin: (username: String, password: String, totpCode: String?, recoveryCode: String?) -> Unit,
    onCancelTotp: () -> Unit,
    onRegister: (username: String, displayName: String, password: String) -> Unit,
) {
    var isRegister by rememberSaveable { mutableStateOf(false) }
    var username by rememberSaveable { mutableStateOf("") }
    var displayName by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var totpCode by rememberSaveable { mutableStateOf("") }
    var obscure by remember { mutableStateOf(true) }
    var localError by remember { mutableStateOf<String?>(null) }

    fun submit() {
        localError = null
        if (username.trim().length < 3) {
            localError = "Username must be at least 3 characters"
            return
        }
        if (isRegister && displayName.trim().isEmpty()) {
            localError = "Display name is required"
            return
        }
        if (password.length < 8) {
            localError = "Password must be at least 8 characters"
            return
        }
        if (isRegister) {
            onRegister(username, displayName, password)
        } else {
            onLogin(username, password, null, null)
        }
    }

    if (authState.totpRequired) {
        TwoFactorChallengeDialog(
            code = totpCode,
            isLoading = authState.isLoading,
            error = authState.error,
            onCodeChange = { totpCode = it },
            onVerify = { submitted ->
                if (submitted.length == 6 && !authState.isLoading) {
                    onLogin(username, password, submitted, null)
                }
            },
            onVerifyRecoveryCode = { recovery ->
                if (recovery.isNotBlank() && !authState.isLoading) {
                    onLogin(username, password, null, recovery.trim())
                }
            },
            onCancel = {
                totpCode = ""
                onCancelTotp()
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Minimal iOS back bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onBack)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Back",
                    tint = PiccioColors.IosBlue,
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    text = "Back",
                    color = PiccioColors.IosBlue,
                    fontSize = 16.sp,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(10.dp))

            Image(
                painter = painterResource(id = R.drawable.ic_piccio_mark),
                contentDescription = "Piccio",
                modifier = Modifier.size(46.dp),
            )

            Spacer(Modifier.height(14.dp))

            Text(
                text = if (isRegister) "Create account" else "Sign in",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                letterSpacing = (-0.4).sp,
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = if (isRegister) {
                    "Your encryption keys are generated on this device."
                } else {
                    "Enter your username and password to continue."
                },
                fontSize = 13.5.sp,
                color = PiccioColors.DarkTextSecondary,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(22.dp))

            // Minimal iOS frosted segmented toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .glassSurface(
                        shape = RoundedCornerShape(12.dp),
                        fillColor = PiccioColors.GlassFillLight,
                        borderWidth = 0.7.dp,
                    )
                    .padding(3.dp),
            ) {
                AuthSegmentTab(
                    label = "Sign In",
                    selected = !isRegister,
                    onClick = { isRegister = false; localError = null },
                    modifier = Modifier.weight(1f),
                )
                AuthSegmentTab(
                    label = "Create Account",
                    selected = isRegister,
                    onClick = { isRegister = true; localError = null },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(18.dp))

            // Grouped minimal iOS glass input card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .glassSurface(shape = RoundedCornerShape(16.dp)),
            ) {
                MinimalAuthField(
                    value = username,
                    onValueChange = { username = it },
                    placeholder = "Username",
                    leadingIcon = Icons.Rounded.AlternateEmail,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Next,
                    ),
                )

                if (isRegister) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 46.dp),
                        thickness = 0.5.dp,
                        color = Color.White.copy(alpha = 0.08f),
                    )
                    MinimalAuthField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        placeholder = "Display name",
                        leadingIcon = Icons.Outlined.Person,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(start = 46.dp),
                    thickness = 0.5.dp,
                    color = Color.White.copy(alpha = 0.08f),
                )

                MinimalAuthField(
                    value = password,
                    onValueChange = { password = it },
                    placeholder = "Password",
                    leadingIcon = Icons.Outlined.Lock,
                    visualTransformation = if (obscure) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    trailing = {
                        IconButton(onClick = { obscure = !obscure }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                if (obscure) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "Toggle password",
                                tint = PiccioColors.DarkTextSecondary,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    },
                )
            }

            val displayErr = localError ?: authState.error
            if (displayErr != null) {
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PiccioColors.Danger.copy(alpha = 0.14f))
                        .border(0.8.dp, PiccioColors.Danger.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Text(displayErr, color = PiccioColors.Danger, fontSize = 13.sp)
                }
            }

            Spacer(Modifier.height(20.dp))

            // Primary Submit CTA
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .let { mod ->
                        if (authState.isLoading) mod else mod.bouncyClick(pressedScale = 0.96f, onClick = ::submit)
                    }
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (authState.isLoading) PiccioColors.IosBlue.copy(alpha = 0.6f)
                        else PiccioColors.IosBlue,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (authState.isLoading) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    Text(
                        text = if (isRegister) "Create Account" else "Continue",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun AuthSegmentTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier = modifier
            .height(34.dp)
            .let { mod ->
                if (selected) {
                    mod.glassSurface(
                        shape = shape,
                        fillColor = PiccioColors.GlassActiveNeutralFill,
                        borderWidth = 0.6.dp,
                        borderBrush = Brush.linearGradient(
                            listOf(PiccioColors.GlassActiveNeutralBorder, Color.White.copy(alpha = 0.06f)),
                        ),
                    )
                } else {
                    mod.clip(shape)
                }
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) Color.White else PiccioColors.DarkTextSecondary,
        )
    }
}

@Composable
private fun MinimalAuthField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leadingIcon: ImageVector,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = PiccioColors.DarkTextSecondary,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(12.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = PiccioColors.DarkTextSecondary,
                    fontSize = 15.5.sp,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 15.5.sp),
                cursorBrush = SolidColor(PiccioColors.IosBlue),
                visualTransformation = visualTransformation,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(6.dp))
            trailing()
        }
    }
}
