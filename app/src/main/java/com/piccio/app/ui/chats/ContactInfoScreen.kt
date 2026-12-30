package com.piccio.app.ui.chats

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.piccio.app.core.di.AppContainer
import com.piccio.app.data.model.CallType
import com.piccio.app.data.model.ChatMessage
import com.piccio.app.data.model.MessageKind
import com.piccio.app.data.model.PublicUser
import com.piccio.app.ui.theme.GlassAmbientBackground
import com.piccio.app.ui.theme.PiccioColors
import com.piccio.app.ui.theme.bouncyClick
import com.piccio.app.ui.theme.glassSurface
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale

private val LINK_FINDER = Regex("""https?://\S+""")

/**
 * Minimal iOS-style Contact Info screen:
 * - Large tappable profile photo (opens full-screen viewer)
 * - Display name, @username, live online/last-seen status
 * - 3 frosted glass action cards: Audio, Video, Verify E2EE
 * - Interactive Media, Links & Docs browser (decrypted local photos, audio/files, links)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactInfoScreen(
    container: AppContainer,
    peerUserId: String,
    fallbackTitle: String,
    onBack: () -> Unit,
    onRequestCall: (CallType) -> Unit,
    onOpenSafetyNumber: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val convId = remember(peerUserId) { ChatMessage.dmConversationId(peerUserId) }

    val messagesFlow = remember(convId) { container.db.observeMessages(convId, limit = 0) }
    val messages by messagesFlow.collectAsState(initial = emptyList())
    val presenceMap by container.chatEngine.presenceMap.collectAsState()
    val blockedIds by container.socialRepo.blockedIds.collectAsState()
    val friendIds by container.socialRepo.friendIds.collectAsState()
    val incomingRequests by container.socialRepo.incomingRequests.collectAsState()
    val outgoingRequests by container.socialRepo.outgoingRequests.collectAsState()
    var contact by remember(peerUserId) { mutableStateOf<PublicUser?>(null) }

    var showFullAvatar by remember { mutableStateOf(false) }
    var showMediaSheet by remember { mutableStateOf(false) }
    var previewFile by remember { mutableStateOf<File?>(null) }
    var showBlockConfirm by remember { mutableStateOf(false) }
    var showRemoveFriendConfirm by remember { mutableStateOf(false) }
    var socialBusy by remember { mutableStateOf(false) }

    val isBlocked = peerUserId in blockedIds
    val isFriend = peerUserId in friendIds
    val incomingReq = remember(incomingRequests, peerUserId) {
        incomingRequests.firstOrNull { it.userId == peerUserId }
    }
    val hasOutgoingReq = remember(outgoingRequests, peerUserId) {
        outgoingRequests.any { it.userId == peerUserId }
    }

    LaunchedEffect(peerUserId) {
        contact = runCatching { container.db.getContact(peerUserId) }.getOrNull()
        runCatching { container.chatEngine.fetchAndSubscribePresence(peerUserId) }
        val fresh = runCatching { container.authRepo.refreshContactProfile(peerUserId, force = true) }.getOrNull()
        if (fresh != null) contact = fresh
        launch { runCatching { container.socialRepo.refreshBlocked() } }
        launch { runCatching { container.socialRepo.refreshFriends() } }
        launch { runCatching { container.socialRepo.refreshFriendRequests() } }
    }

    val displayName = contact?.bestName?.ifBlank { null } ?: fallbackTitle
    val username = contact?.username?.takeIf { it.isNotBlank() }
    val avatarUrl = contact?.avatarUrl?.takeIf { it.isNotBlank() }

    val presence = presenceMap[peerUserId]
    val statusText = when {
        presence?.isOnline == true -> "Online"
        presence?.lastSeenAt != null -> {
            val formatted = runCatching {
                val dt = Date(Instant.parse(presence.lastSeenAt).toEpochMilli())
                SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(dt)
            }.getOrDefault(presence.lastSeenAt)
            "Last seen $formatted"
        }

        else -> "Available"
    }

    val photoMessages = remember(messages) {
        messages.filter { it.kind == MessageKind.IMAGE && it.media != null }.asReversed()
    }
    val docAndAudioMessages = remember(messages) {
        messages.filter { (it.kind == MessageKind.FILE || it.kind == MessageKind.AUDIO) && it.media != null }
            .asReversed()
    }
    val sharedLinks = remember(messages) {
        messages.asReversed().flatMap { m ->
            LINK_FINDER.findAll(m.text).map { it.value to m.createdAtMs }.toList()
        }
    }
    val totalMediaCount = photoMessages.size + docAndAudioMessages.size + sharedLinks.size
    val callCount = remember(messages) { messages.count { it.kind == MessageKind.CALL } }

    fun openAttachment(msg: ChatMessage) {
        val media = msg.media ?: return
        scope.launch {
            runCatching {
                val file = container.mediaRepo.downloadAndDecrypt(msg.id, media)
                if (msg.kind == MessageKind.IMAGE) {
                    previewFile = file
                } else {
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file,
                    )
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, media.mimeType)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(intent)
                }
            }.onFailure { onShowMessage("Could not open attachment: ${it.message}") }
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
            // Minimal iOS top bar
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
                        Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = PiccioColors.IosBlue,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Text(
                    text = "Contact info",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(6.dp))

                // Large tappable Profile Picture
                Box(
                    modifier = Modifier
                        .size(112.dp)
                        .bouncyClick(pressedScale = 0.95f) {
                            if (avatarUrl != null) showFullAvatar = true
                        }
                        .glassSurface(
                            shape = CircleShape,
                            fillColor = PiccioColors.GlassAvatarNeutral,
                            borderWidth = 1.dp,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (avatarUrl != null) {
                        AsyncImage(
                            model = avatarUrl,
                            contentDescription = displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape),
                        )
                    } else {
                        Text(
                            text = displayName.firstOrNull()?.uppercase() ?: "?",
                            fontSize = 42.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = displayName,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (username != null) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "@$username",
                        fontSize = 15.sp,
                        color = PiccioColors.DarkTextSecondary,
                    )
                }

                Spacer(Modifier.height(20.dp))

                // 3-column iOS Quick Action Glass Cards (Audio | Video | Verify)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ContactActionTile(
                        icon = Icons.Outlined.Call,
                        label = "Audio",
                        onClick = { onRequestCall(CallType.AUDIO) },
                        modifier = Modifier.weight(1f),
                    )
                    ContactActionTile(
                        icon = Icons.Outlined.Videocam,
                        label = "Video",
                        onClick = { onRequestCall(CallType.VIDEO) },
                        modifier = Modifier.weight(1f),
                    )
                    ContactActionTile(
                        icon = Icons.Rounded.VerifiedUser,
                        label = "Verify",
                        onClick = onOpenSafetyNumber,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(16.dp))

                // Status Card (matching screenshot's "Available / date" card)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassSurface(shape = RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (presence?.isOnline == true) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(PiccioColors.OnlineDot),
                            )
                            Spacer(Modifier.width(7.dp))
                        }
                        Text(
                            text = statusText,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "${messages.size} messages • $callCount calls",
                        fontSize = 12.5.sp,
                        color = PiccioColors.DarkTextSecondary,
                    )
                }

                Spacer(Modifier.height(14.dp))

                // Media, links and docs card + inline photo thumbnails
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassSurface(shape = RoundedCornerShape(16.dp)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showMediaSheet = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.Image,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(21.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Media, links and docs",
                            fontSize = 15.5.sp,
                            color = Color.White,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (totalMediaCount > 0) "$totalMediaCount" else "None",
                            fontSize = 14.sp,
                            color = PiccioColors.DarkTextSecondary,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = PiccioColors.DarkTextSecondary.copy(alpha = 0.7f),
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    if (photoMessages.isNotEmpty()) {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = Color.White.copy(alpha = 0.08f),
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(photoMessages.take(10), key = { it.id }) { msg ->
                                val localFile = msg.media?.localPath?.let { File(it) }?.takeIf { it.exists() }
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(PiccioColors.GlassAvatarNeutral)
                                        .clickable { openAttachment(msg) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (localFile != null) {
                                        AsyncImage(
                                            model = localFile,
                                            contentDescription = "Shared photo",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Icon(
                                            Icons.Rounded.DownloadForOffline,
                                            contentDescription = "Decrypt photo",
                                            tint = PiccioColors.IosBlue,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Encryption verification card (accessible cleanly without hijacking Contact Info)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassSurface(shape = RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenSafetyNumber)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Encryption",
                            fontSize = 15.5.sp,
                            color = Color.White,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Messages and calls are end-to-end encrypted. Tap to verify safety number.",
                            fontSize = 12.5.sp,
                            color = PiccioColors.DarkTextSecondary,
                            lineHeight = 17.sp,
                        )
                    }
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = PiccioColors.DarkTextSecondary.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp),
                    )
                }

                Spacer(Modifier.height(14.dp))

                // Friend Status & Block / Unblock Actions Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassSurface(shape = RoundedCornerShape(16.dp)),
                ) {
                    if (!isBlocked) {
                        when {
                            isFriend -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !socialBusy) { showRemoveFriendConfirm = true }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Outlined.PersonRemove,
                                        contentDescription = null,
                                        tint = PiccioColors.DarkTextSecondary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Remove Friend",
                                            fontSize = 15.5.sp,
                                            color = Color.White,
                                        )
                                        Text(
                                            text = "You are friends on Piccio",
                                            fontSize = 12.sp,
                                            color = Color(0xFF30D158),
                                        )
                                    }
                                }
                            }

                            incomingReq != null -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Outlined.PersonAdd,
                                        contentDescription = null,
                                        tint = PiccioColors.IosBlue,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = "Friend request received",
                                        fontSize = 14.5.sp,
                                        color = Color.White,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color.White.copy(alpha = 0.1f))
                                            .clickable(enabled = !socialBusy) {
                                                scope.launch {
                                                    socialBusy = true
                                                    runCatching { container.socialRepo.declineFriendRequest(incomingReq.requestId) }
                                                        .onSuccess { onShowMessage("Declined friend request") }
                                                        .onFailure { onShowMessage("Failed: ${it.message}") }
                                                    socialBusy = false
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                    ) {
                                        Text("Decline", color = Color.White, fontSize = 12.5.sp)
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(PiccioColors.IosBlue)
                                            .clickable(enabled = !socialBusy) {
                                                scope.launch {
                                                    socialBusy = true
                                                    runCatching { container.socialRepo.acceptFriendRequest(incomingReq.requestId) }
                                                        .onSuccess { onShowMessage("Added $displayName as a friend") }
                                                        .onFailure { onShowMessage("Failed: ${it.message}") }
                                                    socialBusy = false
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                    ) {
                                        Text("Accept", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }

                            hasOutgoingReq -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = PiccioColors.DarkTextSecondary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = "Friend Request Sent",
                                        fontSize = 15.5.sp,
                                        color = PiccioColors.DarkTextSecondary,
                                    )
                                }
                            }

                            else -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !socialBusy) {
                                            scope.launch {
                                                socialBusy = true
                                                runCatching { container.socialRepo.sendFriendRequest(peerUserId) }
                                                    .onSuccess { onShowMessage("Friend request sent to $displayName") }
                                                    .onFailure { onShowMessage("Request failed: ${it.message}") }
                                                socialBusy = false
                                            }
                                        }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Outlined.PersonAdd,
                                        contentDescription = null,
                                        tint = PiccioColors.IosBlue,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = "Add Friend",
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = PiccioColors.IosBlue,
                                    )
                                }
                            }
                        }

                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = Color.White.copy(alpha = 0.08f),
                        )
                    }

                    // Block / Unblock Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !socialBusy) {
                                if (isBlocked) {
                                    scope.launch {
                                        socialBusy = true
                                        runCatching { container.socialRepo.unblockUser(peerUserId) }
                                            .onSuccess { onShowMessage("Unblocked $displayName") }
                                            .onFailure { onShowMessage("Unblock failed: ${it.message}") }
                                        socialBusy = false
                                    }
                                } else {
                                    showBlockConfirm = true
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.Block,
                            contentDescription = null,
                            tint = if (isBlocked) PiccioColors.IosBlue else PiccioColors.Danger,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = if (isBlocked) "Unblock $displayName" else "Block $displayName",
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isBlocked) PiccioColors.IosBlue else PiccioColors.Danger,
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showBlockConfirm) {
        AlertDialog(
            onDismissRequest = { showBlockConfirm = false },
            containerColor = PiccioColors.DarkCard,
            title = { Text("Block $displayName?", color = Color.White) },
            text = {
                Text(
                    "Blocked contacts will no longer be able to call you, message you, add you to groups, or see your online status.",
                    color = PiccioColors.DarkTextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBlockConfirm = false
                        scope.launch {
                            socialBusy = true
                            runCatching { container.socialRepo.blockUser(peerUserId) }
                                .onSuccess { onShowMessage("Blocked $displayName") }
                                .onFailure { onShowMessage("Block failed: ${it.message}") }
                            socialBusy = false
                        }
                    },
                ) {
                    Text("Block", color = PiccioColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBlockConfirm = false }) {
                    Text("Cancel", color = PiccioColors.IosBlue)
                }
            },
        )
    }

    if (showRemoveFriendConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveFriendConfirm = false },
            containerColor = PiccioColors.DarkCard,
            title = { Text("Remove $displayName?", color = Color.White) },
            text = {
                Text(
                    "They will be removed from your friends list.",
                    color = PiccioColors.DarkTextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRemoveFriendConfirm = false
                        scope.launch {
                            socialBusy = true
                            runCatching { container.socialRepo.removeFriend(peerUserId) }
                                .onSuccess { onShowMessage("Removed $displayName from friends") }
                                .onFailure { onShowMessage("Remove failed: ${it.message}") }
                            socialBusy = false
                        }
                    },
                ) {
                    Text("Remove", color = PiccioColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveFriendConfirm = false }) {
                    Text("Cancel", color = PiccioColors.IosBlue)
                }
            },
        )
    }

    // Full-screen Profile Picture Viewer (WhatsApp-style zoom/pan/save/share)
    if (showFullAvatar && avatarUrl != null) {
        FullScreenPhotoViewer(
            imageUrl = avatarUrl,
            title = displayName,
            subtitle = username?.let { "@$it" },
            onDismiss = { showFullAvatar = false },
        )
    }

    // Full-screen decrypted shared photo viewer (WhatsApp-style zoom/pan/save/share)
    previewFile?.let { file ->
        FullScreenPhotoViewer(
            imageFile = file,
            title = displayName,
            subtitle = "Shared photo",
            onDismiss = { previewFile = null },
        )
    }

    // Media, Links & Docs Sheet
    if (showMediaSheet) {
        var mediaTab by remember { mutableIntStateOf(0) }
        ModalBottomSheet(
            onDismissRequest = { showMediaSheet = false },
            containerColor = Color(0xF5121215),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(440.dp)
                    .padding(horizontal = 16.dp),
            ) {
                Text(
                    text = "Media, links and docs",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.padding(bottom = 12.dp),
                )

                // Segmented 3-tab glass bar (Media | Docs | Links)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassSurface(
                            shape = RoundedCornerShape(12.dp),
                            fillColor = PiccioColors.GlassFillLight,
                            borderWidth = 0.7.dp,
                        )
                        .padding(3.dp),
                ) {
                    MediaTabChip("Media (${photoMessages.size})", mediaTab == 0, Modifier.weight(1f)) { mediaTab = 0 }
                    MediaTabChip("Docs (${docAndAudioMessages.size})", mediaTab == 1, Modifier.weight(1f)) { mediaTab = 1 }
                    MediaTabChip("Links (${sharedLinks.size})", mediaTab == 2, Modifier.weight(1f)) { mediaTab = 2 }
                }

                Spacer(Modifier.height(14.dp))

                when (mediaTab) {
                    0 -> if (photoMessages.isEmpty()) {
                        EmptyMediaHint("No shared photos yet")
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(photoMessages, key = { it.id }) { msg ->
                                val localFile = msg.media?.localPath?.let { File(it) }?.takeIf { it.exists() }
                                Box(
                                    modifier = Modifier
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(PiccioColors.GlassAvatarNeutral)
                                        .clickable {
                                            showMediaSheet = false
                                            openAttachment(msg)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (localFile != null) {
                                        AsyncImage(
                                            model = localFile,
                                            contentDescription = "Photo",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Icon(
                                            Icons.Rounded.DownloadForOffline,
                                            contentDescription = "Download",
                                            tint = PiccioColors.IosBlue,
                                            modifier = Modifier.size(28.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    1 -> if (docAndAudioMessages.isEmpty()) {
                        EmptyMediaHint("No shared documents or voice notes yet")
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            docAndAudioMessages.forEach { msg ->
                                val m = msg.media ?: return@forEach
                                val dateStr = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
                                    .format(Date(msg.createdAtMs))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .glassSurface(shape = RoundedCornerShape(14.dp))
                                        .clickable { openAttachment(msg) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        if (msg.kind == MessageKind.AUDIO) Icons.Outlined.Mic
                                        else Icons.AutoMirrored.Rounded.InsertDriveFile,
                                        contentDescription = null,
                                        tint = PiccioColors.IosBlue,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (msg.kind == MessageKind.AUDIO) "Voice message" else m.fileName,
                                            color = Color.White,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = dateStr,
                                            color = PiccioColors.DarkTextSecondary,
                                            fontSize = 12.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> if (sharedLinks.isEmpty()) {
                        EmptyMediaHint("No shared links yet")
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            sharedLinks.forEach { (url, ts) ->
                                val dateStr = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
                                    .format(Date(ts))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .glassSurface(shape = RoundedCornerShape(14.dp))
                                        .clickable {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                            }
                                        }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Outlined.Link,
                                        contentDescription = null,
                                        tint = PiccioColors.IosBlue,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = url,
                                            color = PiccioColors.IosBlueLight,
                                            fontSize = 14.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(dateStr, color = PiccioColors.DarkTextSecondary, fontSize = 11.5.sp)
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

@Composable
private fun ContactActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .bouncyClick(pressedScale = 0.94f, onClick = onClick)
            .glassSurface(shape = RoundedCornerShape(16.dp))
            .padding(vertical = 13.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = PiccioColors.IosBlue,
            modifier = Modifier.size(23.dp),
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun MediaTabChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier = modifier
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
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) Color.White else PiccioColors.DarkTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EmptyMediaHint(message: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(message, color = PiccioColors.DarkTextSecondary, fontSize = 14.sp)
    }
}
