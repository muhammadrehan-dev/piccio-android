package com.piccio.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.piccio.app.core.di.AppContainer
import com.piccio.app.data.model.LinkedDevice
import com.piccio.app.ui.theme.GlassAmbientBackground
import com.piccio.app.ui.theme.PiccioColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale

private fun formatDeviceLastSeen(raw: String?): String {
    if (raw.isNullOrBlank()) return "Active"
    return runCatching {
        val ms = Instant.parse(raw).toEpochMilli()
        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(ms))
    }.getOrDefault(raw.substringBefore('T'))
}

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
            // Minimal iOS Top Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onBack)
                        .padding(horizontal = 2.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = PiccioColors.SoftActionIcon,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Text(
                    text = "Linked Devices",
                    color = Color(0xFFECEFF4),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Minimal Borderless Link Piccio Web Card
                item(key = "web_qr_card") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF14161B))
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF222630)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCodeScanner,
                                contentDescription = null,
                                tint = PiccioColors.SoftActionIcon,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Link Piccio Web",
                            color = Color(0xFFECEFF4),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Open web.piccio.muhammadrehan-dev.me on your computer and scan the QR code without logging out this phone.",
                            color = PiccioColors.DarkTextSecondary,
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1E4F5E))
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
                                    modifier = Modifier.size(18.dp),
                                    color = Color(0xFFECEFF4),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.QrCodeScanner,
                                        contentDescription = null,
                                        tint = Color(0xFFECEFF4),
                                        modifier = Modifier.size(17.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Scan QR Code",
                                        color = Color(0xFFECEFF4),
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Enter QR code manually",
                            color = PiccioColors.DarkTextSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showManualDialog = true }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                // Active Sessions Section
                item(key = "sessions_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "ACTIVE SESSIONS",
                            color = PiccioColors.DarkTextSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.5.sp,
                            modifier = Modifier.padding(start = 4.dp),
                        )

                        when {
                            loading -> Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    color = PiccioColors.SoftActionIcon,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(22.dp),
                                )
                            }

                            error != null -> Text(
                                text = error!!,
                                color = PiccioColors.Danger,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                            )

                            else -> Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF14161B)),
                            ) {
                                devices.forEachIndexed { idx, d ->
                                    if (idx > 0) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(start = 58.dp),
                                            thickness = 0.5.dp,
                                            color = Color.White.copy(alpha = 0.07f),
                                        )
                                    }
                                    val isWeb = d.platform.equals("web", ignoreCase = true)
                                    val platformLabel = d.platform.replaceFirstChar { it.uppercase() }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(Color(0xFF222630)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = when {
                                                    isWeb -> Icons.Rounded.Computer
                                                    d.platform.equals("android", true) -> Icons.Rounded.PhoneAndroid
                                                    else -> Icons.Rounded.DevicesOther
                                                },
                                                contentDescription = null,
                                                tint = PiccioColors.SoftActionIcon,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = d.deviceName,
                                                    color = Color(0xFFECEFF4),
                                                    fontWeight = FontWeight.Medium,
                                                    fontSize = 14.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false),
                                                )
                                                if (d.isCurrent) {
                                                    Spacer(Modifier.width(7.dp))
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(Color.White.copy(alpha = 0.08f))
                                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                                    ) {
                                                        Text(
                                                            text = "This phone",
                                                            fontSize = 10.5.sp,
                                                            color = PiccioColors.SoftActionIcon,
                                                            fontWeight = FontWeight.Medium,
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = "$platformLabel • ${formatDeviceLastSeen(d.lastSeenAt)}",
                                                fontSize = 11.5.sp,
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
                                                modifier = Modifier.size(34.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Revoke",
                                                    tint = PiccioColors.Danger,
                                                    modifier = Modifier.size(19.dp),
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
                    color = Color(0xFFECEFF4),
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Only approve if you just scanned this QR code on web.piccio.muhammadrehan-dev.me.",
                        color = Color(0xFFD6DBE4),
                        fontSize = 13.5.sp,
                        lineHeight = 18.sp,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(PiccioColors.Danger.copy(alpha = 0.12f))
                            .padding(10.dp),
                    ) {
                        Text(
                            "Security warning: Linking grants this browser access to your account and messages. Never scan a QR code sent by someone else.",
                            color = PiccioColors.Danger,
                            fontSize = 12.sp,
                            lineHeight = 16.5.sp,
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
                    Text("Link Browser", color = Color(0xFF5EEAD4), fontWeight = FontWeight.SemiBold)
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
            title = { Text("Link Piccio Web", color = Color(0xFFECEFF4), fontWeight = FontWeight.SemiBold) },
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
                    Text("Continue", color = Color(0xFF5EEAD4), fontWeight = FontWeight.SemiBold)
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
