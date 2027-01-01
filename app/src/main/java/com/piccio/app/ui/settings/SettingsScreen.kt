package com.piccio.app.ui.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.res.painterResource
import com.piccio.app.R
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.piccio.app.core.di.AppContainer
import com.piccio.app.ui.games.ChessGameDialog
import com.piccio.app.ui.games.ChessPlayMode
import com.piccio.app.ui.games.OfflineLudoDialog
import com.piccio.app.ui.games.OfflinePokerDialog
import com.piccio.app.ui.theme.GlassCircleButton
import com.piccio.app.ui.theme.PiccioColors
import com.piccio.app.ui.theme.glassSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.min

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    onOpenLinkedDevices: () -> Unit,
    onOpenTwoFactor: () -> Unit,
    onOpenStarredMessages: () -> Unit,
    onOpenMusicLibrary: () -> Unit,
    onOpenPrivacySettings: () -> Unit,
    onOpenFriends: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenSafetyNumbers: () -> Unit,
    bottomBarClearance: androidx.compose.ui.unit.Dp = 128.dp,
) {
    val context = LocalContext.current
    val authState by container.authState.collectAsState()
    val incomingRequests by container.socialRepo.incomingRequests.collectAsState()
    val blockedUsers by container.socialRepo.blockedUsers.collectAsState()
    val likedMusic by container.musicRepo.likedTracks.collectAsState()
    val offlineMusic by container.musicRepo.downloadedTracks.collectAsState()
    val musicHistoryTotal by container.musicRepo.historyTotal.collectAsState()
    val user = authState.user
    val scope = rememberCoroutineScope()

    var opkCount by remember { mutableStateOf<Int?>(null) }
    var checkingOpk by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showAvatarSheet by remember { mutableStateOf(false) }
    var showOfflineChessBot by remember { mutableStateOf(false) }
    var showLearnChess by remember { mutableStateOf(false) }
    var showOfflinePoker by remember { mutableStateOf(false) }
    var showOfflineLudo by remember { mutableStateOf(false) }
    var uploadingAvatar by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    fun handleSelectedAvatarUri(uri: Uri) {
        scope.launch {
            uploadingAvatar = true
            statusBanner = null
            runCatching {
                val jpegBytes = withContext(Dispatchers.IO) {
                    compressSquareAvatarJpeg(context, uri)
                }
                container.uploadAvatar(jpegBytes)
            }.onSuccess {
                statusBanner = "Profile photo updated"
            }.onFailure { err ->
                statusBanner = "Photo upload failed: ${err.message}"
            }
            uploadingAvatar = false
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) handleSelectedAvatarUri(uri)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { ok ->
        val file = pendingCameraFile
        pendingCameraFile = null
        if (ok && file != null && file.exists()) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            handleSelectedAvatarUri(uri)
        } else {
            runCatching { file?.delete() }
        }
    }

    fun launchAvatarCamera() {
        runCatching {
            val file = File(context.cacheDir, "avatar_cam_${System.currentTimeMillis()}.jpg")
            pendingCameraFile = file
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            cameraLauncher.launch(uri)
        }.onFailure {
            galleryLauncher.launch("image/*")
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) launchAvatarCamera() else galleryLauncher.launch("image/*")
    }

    LaunchedEffect(Unit) {
        checkingOpk = true
        runCatching { container.authRepo.getRemoteOpkCount() }.onSuccess { opkCount = it }
        checkingOpk = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = bottomBarClearance),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "Profile",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            letterSpacing = (-0.5).sp,
        )

        // Clean uniform smoked OLED profile card
        if (user != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF14171D))
                    .glassSurface(
                        shape = RoundedCornerShape(20.dp),
                        fillColor = Color(0xFF14171D),
                        borderWidth = 0.6.dp,
                    )
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Tappable avatar with camera badge overlay
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clickable(enabled = !uploadingAvatar) { showAvatarSheet = true },
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(PiccioColors.GlassAvatarNeutral),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!user.avatarUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = user.avatarUrl,
                                contentDescription = "Profile Photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape),
                            )
                        } else {
                            Text(
                                user.bestName.firstOrNull()?.uppercase() ?: "?",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }
                        if (uploadingAvatar) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .align(Alignment.BottomEnd)
                            .clip(CircleShape)
                            .background(Color(0xFF262930))
                            .border(1.5.dp, Color(0xFF14171D), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.PhotoCamera,
                            contentDescription = "Change Photo",
                            tint = PiccioColors.SoftActionIcon,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }

                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = user.bestName,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.5.sp,
                        color = Color.White,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "@${user.username}",
                        fontSize = 13.5.sp,
                        color = PiccioColors.DarkTextSecondary,
                        maxLines = 1,
                    )
                }
                GlassCircleButton(onClick = { showEditDialog = true }, size = 34.dp) {
                    Icon(
                        Icons.Rounded.Edit,
                        "Edit Name",
                        tint = PiccioColors.SoftActionIcon,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }

        if (statusBanner != null) {
            Text(
                text = statusBanner!!,
                fontSize = 12.5.sp,
                color = if (statusBanner!!.startsWith("Photo upload failed")) PiccioColors.Danger else PiccioColors.IosBlueLight,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }

        // Section 1: Account & Privacy (uniform iOS grouped card, crisp icon tiles, single-line subtitles)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF14171D)),
        ) {
            SettingsRowItem(
                icon = Icons.Rounded.Lock,
                iconBg = PiccioColors.SubtleTileBg,
                title = "Privacy & Blocked",
                subtitle = if (blockedUsers.isNotEmpty()) "${blockedUsers.size} blocked • Groups & calls" else "Groups, messages & blocked",
                onClick = onOpenPrivacySettings,
            )
            HorizontalDivider(
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.07f),
                modifier = Modifier.padding(start = 58.dp),
            )
            SettingsRowItem(
                icon = Icons.Rounded.Group,
                iconBg = PiccioColors.SubtleTileBg,
                title = "Friends & Requests",
                subtitle = if (incomingRequests.isNotEmpty()) "${incomingRequests.size} pending request(s)" else "Friends list & requests",
                subtitleColor = if (incomingRequests.isNotEmpty()) PiccioColors.SoftActionIcon else PiccioColors.DarkTextSecondary,
                badgeCount = incomingRequests.size,
                onClick = onOpenFriends,
            )
            HorizontalDivider(
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.07f),
                modifier = Modifier.padding(start = 58.dp),
            )
            SettingsRowItem(
                icon = Icons.Rounded.Devices,
                iconBg = PiccioColors.SubtleTileBg,
                title = "Linked Devices & Piccio Web",
                subtitle = "Scan QR to link web companion",
                onClick = onOpenLinkedDevices,
            )
            HorizontalDivider(
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.07f),
                modifier = Modifier.padding(start = 58.dp),
            )
            SettingsRowItem(
                icon = Icons.Rounded.Star,
                iconBg = PiccioColors.SubtleTileBg,
                title = "Starred Messages",
                subtitle = "Bookmarked messages on this device",
                onClick = onOpenStarredMessages,
            )
            HorizontalDivider(
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.07f),
                modifier = Modifier.padding(start = 58.dp),
            )
            val musicSub = buildString {
                val parts = mutableListOf<String>()
                if (likedMusic.isNotEmpty()) parts.add("${likedMusic.size} liked")
                if (offlineMusic.isNotEmpty()) parts.add("${offlineMusic.size} offline")
                if (musicHistoryTotal > 0) parts.add("$musicHistoryTotal plays")
                append(
                    if (parts.isNotEmpty()) parts.joinToString(" • ")
                    else "History, liked, offline & taste",
                )
            }
            SettingsRowItem(
                icon = Icons.Rounded.LibraryMusic,
                iconBg = PiccioColors.SubtleTileBg,
                title = "Music Library & Taste",
                subtitle = musicSub,
                onClick = onOpenMusicLibrary,
            )
        }

        // Section: Offline Games & Practice (completely separate from online chat games)
        Text(
            text = "OFFLINE GAMES & PRACTICE",
            color = PiccioColors.DarkTextSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(start = 10.dp, top = 4.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF14171D)),
        ) {
            SettingsRowItem(
                icon = Icons.Rounded.SmartToy,
                iconBg = PiccioColors.SubtleTileBg,
                title = "Chess vs Bots",
                subtitle = "Play offline against 4 AI bots with live tips",
                onClick = { showOfflineChessBot = true },
            )
            HorizontalDivider(
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.07f),
                modifier = Modifier.padding(start = 58.dp),
            )
            SettingsRowItem(
                icon = Icons.Rounded.School,
                iconBg = PiccioColors.SubtleTileBg,
                title = "Learn Chess",
                subtitle = "8 interactive Coach lessons & chess terms",
                onClick = { showLearnChess = true },
            )
            HorizontalDivider(
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.07f),
                modifier = Modifier.padding(start = 58.dp),
            )
            SettingsRowItem(
                icon = Icons.Rounded.Style,
                iconBg = PiccioColors.SubtleTileBg,
                title = "Poker vs Bots",
                subtitle = "Offline Texas Hold'em table with AI players",
                onClick = { showOfflinePoker = true },
            )
            HorizontalDivider(
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.07f),
                modifier = Modifier.padding(start = 58.dp),
            )
            SettingsRowItem(
                icon = Icons.Rounded.Casino,
                iconBg = PiccioColors.SubtleTileBg,
                title = "Ludo vs Bots",
                subtitle = "Offline 2–4 player Ludo against AI bots",
                onClick = { showOfflineLudo = true },
            )
        }

        // Section 2: Security & Encryption
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF14171D)),
        ) {
            SettingsRowItem(
                icon = Icons.Rounded.Security,
                iconBg = PiccioColors.SubtleTileBg,
                title = "Two-Factor Auth (2FA)",
                subtitle = "Authenticator app protection",
                onClick = onOpenTwoFactor,
            )
            HorizontalDivider(
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.07f),
                modifier = Modifier.padding(start = 58.dp),
            )
            SettingsRowItem(
                icon = Icons.Rounded.VerifiedUser,
                iconBg = PiccioColors.SubtleTileBg,
                title = "Safety Numbers",
                subtitle = "Verify E2EE identity keys",
                onClick = onOpenSafetyNumbers,
            )
            HorizontalDivider(
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.07f),
                modifier = Modifier.padding(start = 58.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(PiccioColors.SubtleTileBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VpnKey,
                        contentDescription = null,
                        tint = PiccioColors.SoftActionIcon,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Encryption Keys",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                    )
                    Text(
                        text = opkCount?.let { "$it PreKeys ready on server" } ?: "Tap to verify PreKeys",
                        fontSize = 12.5.sp,
                        color = PiccioColors.DarkTextSecondary,
                        maxLines = 1,
                    )
                }
                if (checkingOpk) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = PiccioColors.SoftActionIcon,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Text(
                        text = "Check",
                        color = PiccioColors.SoftActionIcon,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable {
                                scope.launch {
                                    checkingOpk = true
                                    val c = container.authRepo.checkAndReplenishPreKeys()
                                    if (c >= 0) opkCount = c
                                    checkingOpk = false
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.07f),
                modifier = Modifier.padding(start = 58.dp),
            )
            SettingsRowItem(
                icon = Icons.Rounded.Info,
                iconBg = PiccioColors.SubtleTileBg,
                title = "About Piccio",
                subtitle = "Beta 0.9.12.7 • Creator & data safety",
                onClick = onOpenAbout,
            )
        }

        Spacer(Modifier.height(4.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .glassSurface(
                    shape = RoundedCornerShape(20.dp),
                    fillColor = PiccioColors.Danger.copy(alpha = 0.14f),
                    borderBrush = Brush.linearGradient(
                        listOf(
                            PiccioColors.Danger.copy(alpha = 0.55f),
                            PiccioColors.Danger.copy(alpha = 0.18f),
                        ),
                    ),
                )
                .clickable { container.logout() },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Rounded.Logout, null, tint = PiccioColors.Danger)
            Spacer(Modifier.width(8.dp))
            Text("Log Out", color = PiccioColors.Danger, fontWeight = FontWeight.SemiBold)
        }

        // Minimal Piccio brand mark & copyright footer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .clickable(onClick = onOpenAbout),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_piccio_mark),
                    contentDescription = "Piccio",
                    alpha = 0.65f,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = "Piccio Beta 0.9.12.7 • End-to-End Encrypted",
                    fontSize = 12.sp,
                    color = PiccioColors.DarkTextSecondary.copy(alpha = 0.8f),
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = "Copyright © 2026 CH4_Ezio",
                fontSize = 11.5.sp,
                color = PiccioColors.DarkTextSecondary.copy(alpha = 0.65f),
            )
        }
    }

    if (showAvatarSheet && user != null) {
        ModalBottomSheet(
            onDismissRequest = { showAvatarSheet = false },
            containerColor = Color(0xF5161618),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Profile Photo",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                AvatarSheetAction(
                    icon = Icons.Rounded.Image,
                    label = "Choose from Photos",
                    tint = PiccioColors.IosBlue,
                    onClick = {
                        showAvatarSheet = false
                        galleryLauncher.launch("image/*")
                    },
                )
                AvatarSheetAction(
                    icon = Icons.Outlined.PhotoCamera,
                    label = "Take Photo",
                    tint = Color.White,
                    onClick = {
                        showAvatarSheet = false
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            launchAvatarCamera()
                        } else {
                            cameraPermLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                )
                if (!user.avatarUrl.isNullOrBlank()) {
                    AvatarSheetAction(
                        icon = Icons.Outlined.DeleteOutline,
                        label = "Remove Photo",
                        tint = PiccioColors.Danger,
                        onClick = {
                            showAvatarSheet = false
                            scope.launch {
                                uploadingAvatar = true
                                statusBanner = null
                                runCatching { container.deleteAvatar() }
                                    .onSuccess { statusBanner = "Profile photo removed" }
                                    .onFailure { statusBanner = "Photo upload failed: ${it.message}" }
                                uploadingAvatar = false
                            }
                        },
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showEditDialog && user != null) {
        var nameInput by remember(user) { mutableStateOf(user.displayName) }
        AlertDialog(
            containerColor = PiccioColors.DarkCard,
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit Display Name", color = Color.White) },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEditDialog = false
                        if (nameInput.isNotBlank()) {
                            scope.launch {
                                runCatching { container.updateProfile(nameInput, user.avatarUrl) }
                            }
                        }
                    },
                ) { Text("Save", color = PiccioColors.IosBlue) }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showOfflineChessBot) {
        ChessGameDialog(
            container = container,
            initialMode = ChessPlayMode.BOT,
            onDismiss = { showOfflineChessBot = false },
        )
    }

    if (showLearnChess) {
        ChessGameDialog(
            container = container,
            initialMode = ChessPlayMode.TUTORIAL,
            onDismiss = { showLearnChess = false },
        )
    }

    if (showOfflinePoker) {
        OfflinePokerDialog(
            humanName = user?.bestName?.ifBlank { null } ?: "You",
            onDismiss = { showOfflinePoker = false },
        )
    }

    if (showOfflineLudo) {
        OfflineLudoDialog(
            humanName = user?.bestName?.ifBlank { null } ?: "You",
            onDismiss = { showOfflineLudo = false },
        )
    }
}

@Composable
private fun AvatarSheetAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glassSurface(shape = RoundedCornerShape(14.dp), fillColor = PiccioColors.GlassFillLight)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, color = tint, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * Decodes, center-crops to a square, scales to 320x320, and compresses to JPEG <= 450 KB
 * (matching backend POST /api/v1/auth/me/avatar <= 512 KB requirement).
 */
@Composable
private fun SettingsRowItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconBg: Color,
    title: String,
    subtitle: String,
    subtitleColor: Color = PiccioColors.DarkTextSecondary,
    badgeCount: Int = 0,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = PiccioColors.SoftActionIcon,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontSize = 12.5.sp,
                color = subtitleColor,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(PiccioColors.IosBlue)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "$badgeCount",
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.width(6.dp))
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = PiccioColors.DarkTextSecondary.copy(alpha = 0.65f),
            modifier = Modifier.size(19.dp),
        )
    }
}

private fun compressSquareAvatarJpeg(context: Context, uri: Uri): ByteArray {
    // 1. Probe bounds to avoid OOM on 3 GB RAM phones when picking 12 MP+ photos
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val minDim = min(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
    var sampleSize = 1
    while (minDim / (sampleSize * 2) >= 360) sampleSize *= 2

    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val raw = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, decodeOpts)
    } ?: error("Could not decode image")

    val side = min(raw.width, raw.height)
    val x = (raw.width - side) / 2
    val y = (raw.height - side) / 2
    val cropped = Bitmap.createBitmap(raw, x, y, side, side)
    if (cropped != raw) raw.recycle()

    val scaled = if (side > 360) {
        Bitmap.createScaledBitmap(cropped, 360, 360, true).also {
            if (it != cropped) cropped.recycle()
        }
    } else {
        cropped
    }

    var quality = 86
    var outBytes: ByteArray
    do {
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        outBytes = baos.toByteArray()
        quality -= 10
    } while (outBytes.size > 450 * 1024 && quality >= 35)

    scaled.recycle()
    return outBytes
}
