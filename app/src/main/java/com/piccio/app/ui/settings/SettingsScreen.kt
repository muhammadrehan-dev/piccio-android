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
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.piccio.app.R
import com.piccio.app.core.di.AppContainer
import com.piccio.app.ui.games.ChessGameDialog
import com.piccio.app.ui.games.ChessPlayMode
import com.piccio.app.ui.games.OfflineGamesHubSheet
import com.piccio.app.ui.games.OfflineLudoDialog
import com.piccio.app.ui.games.OfflinePokerDialog
import com.piccio.app.ui.theme.PiccioColors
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
    var showGamesHub by remember { mutableStateOf(false) }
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

    val musicTrailing = remember(likedMusic.size, offlineMusic.size, musicHistoryTotal) {
        when {
            offlineMusic.isNotEmpty() -> "${offlineMusic.size} offline"
            likedMusic.isNotEmpty() -> "${likedMusic.size} liked"
            musicHistoryTotal > 0 -> "$musicHistoryTotal plays"
            else -> null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = bottomBarClearance),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Profile",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFECEFF4),
            letterSpacing = (-0.5).sp,
        )

        // Compact borderless iOS Profile Header Card
        if (user != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF14161B))
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clickable(enabled = !uploadingAvatar) { showAvatarSheet = true },
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .align(Alignment.Center)
                            .clip(CircleShape)
                            .background(Color(0xFF22252C)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!user.avatarUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = user.avatarUrl,
                                contentDescription = "Profile Photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                user.bestName.firstOrNull()?.uppercase() ?: "?",
                                fontSize = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFECEFF4),
                            )
                        }
                        if (uploadingAvatar) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.55f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = Color(0xFFECEFF4),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(19.dp)
                            .align(Alignment.BottomEnd)
                            .clip(CircleShape)
                            .background(Color(0xFF262A34))
                            .border(1.5.dp, Color(0xFF14161B), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.PhotoCamera,
                            contentDescription = "Change Photo",
                            tint = PiccioColors.SoftActionIcon,
                            modifier = Modifier.size(10.dp),
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = user.bestName,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.5.sp,
                        color = Color(0xFFECEFF4),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "@${user.username}",
                        fontSize = 12.5.sp,
                        color = PiccioColors.DarkTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.07f))
                        .clickable { showEditDialog = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = "Edit Name",
                        tint = PiccioColors.SoftActionIcon,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }

        if (statusBanner != null) {
            Text(
                text = statusBanner!!,
                fontSize = 12.sp,
                color = if (statusBanner!!.startsWith("Photo upload failed")) PiccioColors.Danger else Color(0xFF5EEAD4),
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        // Section 1: Minimal Borderless iOS Settings Group
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF14161B)),
        ) {
            MinimalProfileRow(
                icon = Icons.Outlined.Lock,
                title = "Privacy & Blocked",
                trailingText = if (blockedUsers.isNotEmpty()) "${blockedUsers.size} blocked" else null,
                onClick = onOpenPrivacySettings,
            )
            ProfileHairline()
            MinimalProfileRow(
                icon = Icons.Outlined.Devices,
                title = "Linked Devices",
                onClick = onOpenLinkedDevices,
            )
            ProfileHairline()
            MinimalProfileRow(
                icon = Icons.Outlined.StarOutline,
                title = "Starred Messages",
                onClick = onOpenStarredMessages,
            )
            ProfileHairline()
            MinimalProfileRow(
                icon = Icons.Outlined.LibraryMusic,
                title = "Music Library",
                trailingText = musicTrailing,
                onClick = onOpenMusicLibrary,
            )
            ProfileHairline()
            MinimalProfileRow(
                icon = Icons.Outlined.SportsEsports,
                title = "Games & Practice",
                onClick = { showGamesHub = true },
            )
        }

        // Section 2: Security & About
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF14161B)),
        ) {
            MinimalProfileRow(
                icon = Icons.Outlined.Shield,
                title = "Two-Factor Auth",
                onClick = onOpenTwoFactor,
            )
            ProfileHairline()
            MinimalProfileRow(
                icon = Icons.Outlined.VerifiedUser,
                title = "Safety Numbers",
                onClick = onOpenSafetyNumbers,
            )
            ProfileHairline()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !checkingOpk) {
                        scope.launch {
                            checkingOpk = true
                            val c = container.authRepo.checkAndReplenishPreKeys()
                            if (c >= 0) opkCount = c
                            checkingOpk = false
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.VpnKey,
                    contentDescription = null,
                    tint = PiccioColors.SoftActionIcon,
                    modifier = Modifier.size(19.dp),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Encryption Keys",
                    fontSize = 14.5.sp,
                    color = Color(0xFFECEFF4),
                    modifier = Modifier.weight(1f),
                )
                if (checkingOpk) {
                    CircularProgressIndicator(
                        strokeWidth = 1.8.dp,
                        color = PiccioColors.SoftActionIcon,
                        modifier = Modifier.size(15.dp),
                    )
                } else {
                    Text(
                        text = opkCount?.let { "$it ready" } ?: "Check",
                        color = PiccioColors.DarkTextSecondary,
                        fontSize = 12.5.sp,
                    )
                }
            }
            ProfileHairline()
            MinimalProfileRow(
                icon = Icons.Outlined.Info,
                title = "About Piccio",
                trailingText = "0.9.13.1",
                onClick = onOpenAbout,
            )
        }

        // Section 3: Slim Borderless Log Out Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF14161B))
                .clickable { container.logout() }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Logout,
                contentDescription = null,
                tint = PiccioColors.Danger,
                modifier = Modifier.size(19.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = "Log Out",
                color = PiccioColors.Danger,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        // Clean frameless Piccio watermark footer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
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
                    alpha = 0.55f,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Piccio Beta 0.9.13.1 • E2EE",
                    fontSize = 11.5.sp,
                    color = PiccioColors.DarkTextSecondary.copy(alpha = 0.7f),
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Copyright © 2026 CH4_Ezio",
                fontSize = 11.sp,
                color = PiccioColors.DarkTextSecondary.copy(alpha = 0.58f),
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = "Copyright © 2026 Moonlit Haze",
                fontSize = 11.sp,
                color = PiccioColors.DarkTextSecondary.copy(alpha = 0.52f),
            )
        }
    }

    if (showGamesHub) {
        OfflineGamesHubSheet(
            onPlayChessBots = { showOfflineChessBot = true },
            onLearnChess = { showLearnChess = true },
            onPlayPokerBots = { showOfflinePoker = true },
            onPlayLudoBots = { showOfflineLudo = true },
            onDismiss = { showGamesHub = false },
        )
    }

    if (showAvatarSheet && user != null) {
        ModalBottomSheet(
            onDismissRequest = { showAvatarSheet = false },
            containerColor = Color(0xFA14161B),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp, bottom = 8.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f)),
                )
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Profile Photo",
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFECEFF4),
                    modifier = Modifier.padding(start = 4.dp),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF1A1D24)),
                ) {
                    AvatarSheetAction(
                        icon = Icons.Rounded.Image,
                        label = "Choose from Photos",
                        tint = Color(0xFFECEFF4),
                        onClick = {
                            showAvatarSheet = false
                            galleryLauncher.launch("image/*")
                        },
                    )
                    ProfileHairline()
                    AvatarSheetAction(
                        icon = Icons.Outlined.PhotoCamera,
                        label = "Take Photo",
                        tint = Color(0xFFECEFF4),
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
                        ProfileHairline()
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
                }
            }
        }
    }

    if (showEditDialog && user != null) {
        var nameInput by remember(user) { mutableStateOf(user.displayName) }
        AlertDialog(
            containerColor = PiccioColors.DarkCard,
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit Display Name", color = Color(0xFFECEFF4)) },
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
                ) { Text("Save", color = Color(0xFF5EEAD4), fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text("Cancel", color = PiccioColors.DarkTextSecondary)
                }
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
private fun ProfileHairline() {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = Color.White.copy(alpha = 0.06f),
        modifier = Modifier.padding(start = 46.dp),
    )
}

@Composable
private fun MinimalProfileRow(
    icon: ImageVector,
    title: String,
    trailingText: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = PiccioColors.SoftActionIcon,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            fontSize = 14.5.sp,
            color = Color(0xFFECEFF4),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!trailingText.isNullOrBlank()) {
            Text(
                text = trailingText,
                fontSize = 12.5.sp,
                color = PiccioColors.DarkTextSecondary,
                maxLines = 1,
            )
            Spacer(Modifier.width(4.dp))
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = PiccioColors.DarkTextSecondary.copy(alpha = 0.55f),
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun AvatarSheetAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, color = tint, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * Decodes, center-crops to a square, scales to 320x320, and compresses to JPEG <= 450 KB
 * (matching backend POST /api/v1/auth/me/avatar <= 512 KB requirement).
 */
private fun compressSquareAvatarJpeg(context: Context, uri: Uri): ByteArray {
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
    if (cropped !== raw) raw.recycle()

    val scaled = if (side > 360) {
        Bitmap.createScaledBitmap(cropped, 360, 360, true).also {
            if (it !== cropped) cropped.recycle()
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
