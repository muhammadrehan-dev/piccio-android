package com.piccio.app.ui.settings

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.piccio.app.core.di.AppContainer
import com.piccio.app.data.model.TotpSetupResponse
import com.piccio.app.ui.auth.OtpDigitBoxes
import com.piccio.app.ui.theme.GlassAmbientBackground
import com.piccio.app.ui.theme.PiccioColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TwoFactorSettingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var totpEnabled by remember { mutableStateOf(false) }
    var setupData by remember { mutableStateOf<TotpSetupResponse?>(null) }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var verifyCode by remember { mutableStateOf("") }
    var showDisableDialog by remember { mutableStateOf(false) }
    var disablePassword by remember { mutableStateOf("") }
    var disableCode by remember { mutableStateOf("") }
    var recoveryCodesToSave by remember { mutableStateOf<List<String>>(emptyList()) }
    var recoveryCodesSavedChecked by remember { mutableStateOf(false) }

    fun reloadStatus() {
        scope.launch {
            loading = true
            runCatching { container.authRepo.getTotpStatus() }
                .onSuccess {
                    totpEnabled = it
                    loading = false
                }
                .onFailure {
                    loading = false
                    onShowMessage("Could not load 2FA status: ${it.message}")
                }
        }
    }

    LaunchedEffect(Unit) { reloadStatus() }

    LaunchedEffect(setupData?.otpauthUri) {
        val uri = setupData?.otpauthUri?.takeIf { it.isNotBlank() }
        qrBitmap = if (uri == null) null else withContext(Dispatchers.Default) {
            generateQrBitmap(uri, 512)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        GlassAmbientBackground(modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Minimal iOS Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 8.dp),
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
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = PiccioColors.IosBlue,
                        modifier = Modifier.size(30.dp),
                    )
                    Text("Settings", color = PiccioColors.IosBlue, fontSize = 16.sp)
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = "Two-Factor Auth",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.width(76.dp))
            }

            if (loading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PiccioColors.IosBlue, strokeWidth = 2.dp)
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Status card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF14171D))
                            .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(
                                    if (totpEnabled) Color(0xFF30D158).copy(alpha = 0.16f)
                                    else PiccioColors.IosBlue.copy(alpha = 0.16f),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (totpEnabled) Icons.Rounded.CheckCircle else Icons.Rounded.Security,
                                contentDescription = null,
                                tint = if (totpEnabled) Color(0xFF30D158) else PiccioColors.IosBlue,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (totpEnabled) "2FA Authenticator Enabled" else "Protect Your Account",
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (totpEnabled) {
                                "Every new login requires a 6-digit code from your authenticator app (Google Authenticator, Authy, 1Password, or Bitwarden)."
                            } else {
                                "Add a second layer of security with a TOTP authenticator app so nobody can sign in even if they learn your password."
                            },
                            color = PiccioColors.DarkTextSecondary,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            textAlign = TextAlign.Center,
                        )
                    }

                    if (totpEnabled) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(PiccioColors.Danger.copy(alpha = 0.16f))
                                .border(0.8.dp, PiccioColors.Danger.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                                .clickable(enabled = !busy) { showDisableDialog = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Disable Two-Factor Auth",
                                color = PiccioColors.Danger,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    } else if (setupData == null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(PiccioColors.IosBlue)
                                .clickable(enabled = !busy) {
                                    scope.launch {
                                        busy = true
                                        runCatching { container.authRepo.setupTotp() }
                                            .onSuccess { setupData = it }
                                            .onFailure { onShowMessage("Setup failed: ${it.message}") }
                                        busy = false
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (busy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Text(
                                    text = "Set Up Authenticator App",
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    } else {
                        val setup = setupData!!
                        // Step 1: Scan QR or Copy Secret
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFF14171D))
                                .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "1. Scan QR or copy secret key",
                                color = Color.White,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            qrBitmap?.let { bmp ->
                                Box(
                                    modifier = Modifier
                                        .size(208.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color.White)
                                        .padding(12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "2FA QR Code",
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF1C2028))
                                    .clickable {
                                        clipboard.setText(AnnotatedString(setup.secret))
                                        onShowMessage("Secret key copied")
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = setup.secret,
                                    color = Color.White,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy Secret",
                                    tint = PiccioColors.IosBlue,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        // Step 2: Enter 6-digit code to verify & activate
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFF14171D))
                                .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "2. Enter 6-digit code to verify",
                                color = Color.White,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            OtpDigitBoxes(
                                code = verifyCode,
                                onCodeChange = { verifyCode = it },
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (verifyCode.length == 6 && !busy) PiccioColors.IosBlue
                                        else PiccioColors.IosBlue.copy(alpha = 0.4f),
                                    )
                                    .clickable(enabled = verifyCode.length == 6 && !busy) {
                                        scope.launch {
                                            busy = true
                                            runCatching { container.authRepo.verifyTotp(verifyCode) }
                                                .onSuccess { codes ->
                                                    totpEnabled = true
                                                    setupData = null
                                                    verifyCode = ""
                                                    recoveryCodesSavedChecked = false
                                                    recoveryCodesToSave = codes
                                                    onShowMessage("Two-Factor Authentication enabled")
                                                }
                                                .onFailure { onShowMessage("Invalid code: ${it.message}") }
                                            busy = false
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (busy) "Verifying..." else "Verify & Enable",
                                    color = Color.White,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (recoveryCodesToSave.isNotEmpty()) {
        AlertDialog(
            containerColor = PiccioColors.DarkCard,
            onDismissRequest = {},
            title = {
                Text(
                    "Save Recovery Codes",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Save these single-use backup codes in a safe place. They let you sign in if you lose access to your authenticator app.",
                        color = PiccioColors.DarkTextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0E1117))
                            .border(0.7.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        recoveryCodesToSave.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                pair.forEach { rc ->
                                    Text(
                                        text = rc,
                                        color = Color(0xFF7CEEFF),
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .clickable {
                                clipboard.setText(AnnotatedString(recoveryCodesToSave.joinToString("\n")))
                                recoveryCodesSavedChecked = true
                                onShowMessage("Recovery codes copied")
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy All",
                            tint = PiccioColors.IosBlue,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "Copy All Codes",
                            color = PiccioColors.IosBlue,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { recoveryCodesSavedChecked = !recoveryCodesSavedChecked }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (recoveryCodesSavedChecked) Color(0xFF30D158) else PiccioColors.DarkTextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "I have saved these codes safely",
                            color = Color.White,
                            fontSize = 13.sp,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = recoveryCodesSavedChecked,
                    onClick = {
                        recoveryCodesToSave = emptyList()
                        recoveryCodesSavedChecked = false
                    },
                ) {
                    Text(
                        "Done",
                        color = if (recoveryCodesSavedChecked) PiccioColors.IosBlue else PiccioColors.DarkTextSecondary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
        )
    }

    if (showDisableDialog) {
        AlertDialog(
            containerColor = PiccioColors.DarkCard,
            onDismissRequest = { showDisableDialog = false },
            title = { Text("Disable 2FA", color = Color.White, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Confirm your password and current 6-digit authenticator code.",
                        color = PiccioColors.DarkTextSecondary,
                        fontSize = 13.5.sp,
                    )
                    OutlinedTextField(
                        value = disablePassword,
                        onValueChange = { disablePassword = it },
                        label = { Text("Password", color = PiccioColors.DarkTextSecondary) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = PiccioColors.IosBlue,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "6-digit authenticator code",
                        color = PiccioColors.DarkTextSecondary,
                        fontSize = 12.sp,
                    )
                    OtpDigitBoxes(
                        code = disableCode,
                        onCodeChange = { disableCode = it },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = disablePassword.isNotBlank() && disableCode.length == 6 && !busy,
                    onClick = {
                        scope.launch {
                            busy = true
                            runCatching { container.authRepo.disableTotp(disablePassword, disableCode) }
                                .onSuccess {
                                    totpEnabled = false
                                    showDisableDialog = false
                                    disablePassword = ""
                                    disableCode = ""
                                    onShowMessage("Two-Factor Authentication disabled")
                                }
                                .onFailure { onShowMessage("Disable failed: ${it.message}") }
                            busy = false
                        }
                    },
                ) {
                    Text("Disable", color = PiccioColors.Danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisableDialog = false }) {
                    Text("Cancel", color = PiccioColors.IosBlue)
                }
            },
        )
    }
}

private fun generateQrBitmap(content: String, sizePx: Int): Bitmap? = runCatching {
    val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    for (x in 0 until sizePx) {
        for (y in 0 until sizePx) {
            bmp.setPixel(x, y, if (bitMatrix[x, y]) AndroidColor.BLACK else AndroidColor.WHITE)
        }
    }
    bmp
}.getOrNull()
