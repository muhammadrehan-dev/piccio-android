package com.piccio.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.piccio.app.core.di.AppContainer
import com.piccio.app.data.model.LinkedDevice
import com.piccio.app.ui.theme.GlassAmbientBackground
import com.piccio.app.ui.theme.PiccioColors
import kotlinx.coroutines.launch

@Composable
fun LinkedDevicesScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    var devices by remember { mutableStateOf<List<LinkedDevice>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var approving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showManualDialog by remember { mutableStateOf(false) }
    var manualToken by remember { mutableStateOf("") }
    var pendingQrToApprove by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun reload() {
        scope.launch {
            loading = true
            error = null
            runCatching { container.authRepo.getDevices() }
                .onSuccess { devices = it; loading = false }
                .onFailure { error = it.message; loading = false }
        }
    }

    fun approveScannedQr(rawContent: String) {
        scope.launch {
            approving = true
            runCatching { container.authRepo.approveWebQrLogin(rawContent) }
                .onSuccess {
                    onShowMessage("Piccio Web linked successfully")
                    reload()
                }
                .onFailure { onShowMessage("QR approval failed: ${it.message}") }
            approving = false
        }
    }

    val qrScannerLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val contents = result.contents
        if (!contents.isNullOrBlank()) {
            pendingQrToApprove = contents
        }
    }

    LaunchedEffect(Unit) { reload() }

    Box(modifier = Modifier.fillMaxSize()) {
        GlassAmbientBackground(modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Minimal iOS Header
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
                    text = "Linked Devices",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.width(76.dp))
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Piccio Web QR Login Card
                item(key = "web_qr_card") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF14171D))
                            .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(PiccioColors.IosBlue.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCodeScanner,
                                contentDescription = null,
                                tint = PiccioColors.IosBlue,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Link Piccio Web",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = "Open web.piccio.muhammadrehan-dev.me on your computer and scan the QR code for Web Calls & Screen Sharing without logging out this phone.",
                            color = PiccioColors.DarkTextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(PiccioColors.IosBlue)
                                .clickable(enabled = !approving) {
                                    val opts = ScanOptions().apply {
                                        setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                        setPrompt("Scan Piccio Web QR Code")
                                        setBeepEnabled(false)
                                        setOrientationLocked(false)
                                    }
                                    qrScannerLauncher.launch(opts)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (approving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.QrCodeScanner,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Scan QR Code",
                                        color = Color.White,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = { showManualDialog = true }) {
                            Text(
                                text = "Or enter QR code manually",
                                color = PiccioColors.IosBlue,
                                fontSize = 13.5.sp,
                            )
                        }
                    }
                }

                item(key = "devices_header") {
                    Text(
                        text = "ACTIVE SESSIONS",
                        color = PiccioColors.DarkTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.padding(start = 6.dp, top = 4.dp),
                    )
                }

                when {
                    loading -> item(key = "loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = PiccioColors.IosBlue, strokeWidth = 2.dp)
                        }
                    }

                    error != null -> item(key = "err") {
                        Text(
                            text = error!!,
                            color = PiccioColors.Danger,
                            modifier = Modifier.padding(16.dp),
                        )
                    }

                    else -> items(devices, key = { it.id }) { d ->
                        val isWeb = d.platform.equals("web", ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFF14171D))
                                .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(
                                        if (d.isCurrent || isWeb) PiccioColors.IosBlue.copy(alpha = 0.16f)
                                        else Color.White.copy(alpha = 0.08f),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = when {
                                        isWeb -> Icons.Rounded.Computer
                                        d.platform.equals("android", true) -> Icons.Rounded.PhoneAndroid
                                        else -> Icons.Rounded.DevicesOther
                                    },
                                    contentDescription = null,
                                    tint = if (d.isCurrent || isWeb) PiccioColors.IosBlue else PiccioColors.DarkTextSecondary,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = d.deviceName,
                                        color = Color.White,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 15.sp,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (d.isCurrent) {
                                        Spacer(Modifier.width(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(PiccioColors.IosBlue.copy(alpha = 0.22f))
                                                .padding(horizontal = 7.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                text = "This phone",
                                                fontSize = 11.sp,
                                                color = PiccioColors.IosBlueLight,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "${d.platform.uppercase()} • ${d.lastSeenAt ?: "Active"}",
                                    fontSize = 12.sp,
                                    color = PiccioColors.DarkTextSecondary,
                                )
                            }
                            if (!d.isCurrent) {
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            runCatching { container.authRepo.revokeDevice(d.id) }
                                                .onSuccess {
                                                    onShowMessage("Revoked ${d.deviceName}")
                                                    reload()
                                                }
                                                .onFailure { onShowMessage("Revoke failed: ${it.message}") }
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Revoke",
                                        tint = PiccioColors.Danger,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (pendingQrToApprove != null) {
        val rawQr = pendingQrToApprove!!
        AlertDialog(
            containerColor = PiccioColors.DarkCard,
            onDismissRequest = { if (!approving) pendingQrToApprove = null },
            title = {
                Text(
                    "Link this browser?",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Only approve if you just scanned this QR code on web.piccio.muhammadrehan-dev.me.",
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(PiccioColors.Danger.copy(alpha = 0.14f))
                            .border(0.7.dp, PiccioColors.Danger.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                    ) {
                        Text(
                            "Security warning: Linking grants this browser access to your account and messages. Never scan a QR code sent by someone else.",
                            color = PiccioColors.Danger,
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !approving,
                    onClick = {
                        pendingQrToApprove = null
                        approveScannedQr(rawQr)
                    },
                ) {
                    Text("Link Browser", color = PiccioColors.IosBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !approving,
                    onClick = { pendingQrToApprove = null },
                ) {
                    Text("Cancel", color = PiccioColors.DarkTextSecondary)
                }
            },
        )
    }

    if (showManualDialog) {
        AlertDialog(
            containerColor = PiccioColors.DarkCard,
            onDismissRequest = { showManualDialog = false },
            title = { Text("Link Piccio Web", color = Color.White, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Paste the QR token or piccio://qr-login link from web.piccio.muhammadrehan-dev.me.",
                        color = PiccioColors.DarkTextSecondary,
                        fontSize = 13.sp,
                    )
                    OutlinedTextField(
                        value = manualToken,
                        onValueChange = { manualToken = it },
                        placeholder = { Text("piccio://qr-login?token=...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = manualToken.isNotBlank() && !approving,
                    onClick = {
                        val tok = manualToken
                        manualToken = ""
                        showManualDialog = false
                        pendingQrToApprove = tok
                    },
                ) {
                    Text("Approve", color = PiccioColors.IosBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualDialog = false }) {
                    Text("Cancel", color = PiccioColors.DarkTextSecondary)
                }
            },
        )
    }
}
