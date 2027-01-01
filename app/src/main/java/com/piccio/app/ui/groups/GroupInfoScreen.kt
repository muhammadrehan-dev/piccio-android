package com.piccio.app.ui.groups

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Visibility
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.piccio.app.core.di.AppContainer
import com.piccio.app.core.network.PiccioApiException
import com.piccio.app.data.model.CallType
import com.piccio.app.data.model.ChatMessage
import com.piccio.app.data.model.GroupDetail
import com.piccio.app.data.model.GroupMember
import com.piccio.app.data.model.MessageKind
import com.piccio.app.data.repository.ChatRestriction
import com.piccio.app.ui.chats.FullScreenPhotoViewer
import com.piccio.app.ui.chats.UserSearchScreen
import com.piccio.app.ui.chats.groupAvatarBrush
import com.piccio.app.ui.chats.groupInitials
import com.piccio.app.ui.theme.GlassAmbientBackground
import com.piccio.app.ui.theme.PiccioColors
import com.piccio.app.ui.theme.bouncyClick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

private val GROUP_LINK_FINDER = Regex("""https?://\S+""")

/**
 * Minimal Dark iOS Group Info Screen:
 * - Compact tappable Group Photo (View, Choose, Camera, Remove)
 * - Slim 3-column iOS Quick Action Pills: Audio | Video | Add
 * - Borderless grouped Shared Media, Documents & Voice, Links & Starred Messages card
 * - Compact Group Permissions row (opens slim iOS sheet) + Encryption row
 * - Borderless Participants list with Admin badges & member management sheet
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupInfoScreen(
    container: AppContainer,
    groupId: String,
    onBack: () -> Unit,
    onLeftGroup: () -> Unit,
    onStartGroupCall: (String, String, CallType) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val convId = remember(groupId) { ChatMessage.groupConversationId(groupId) }
    val messagesFlow = remember(convId) { container.db.observeMessages(convId, limit = 0) }
    val messages by messagesFlow.collectAsState(initial = emptyList())

    var contactAvatars by remember(groupId) { mutableStateOf<Map<String, String?>>(emptyMap()) }
    var detail by remember { mutableStateOf<GroupDetail?>(null) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var uploadingAvatar by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    var pickingMember by remember { mutableStateOf(false) }
    var showFullGroupAvatar by remember { mutableStateOf(false) }
    var showAvatarSheet by remember { mutableStateOf(false) }
    var showPermissionsSheet by remember { mutableStateOf(false) }
    var showEditInfoDialog by remember { mutableStateOf(false) }
    var selectedMemberForActions by remember { mutableStateOf<GroupMember?>(null) }
    var confirmLeave by remember { mutableStateOf(false) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var mediaSheetInitialTab by remember { mutableStateOf<Int?>(null) }
    var previewFile by remember { mutableStateOf<File?>(null) }

    val photoMessages = remember(messages) {
        messages.filter { it.kind == MessageKind.IMAGE && it.media != null }.asReversed()
    }
    val docAndAudioMessages = remember(messages) {
        messages.filter { (it.kind == MessageKind.FILE || it.kind == MessageKind.AUDIO) && it.media != null }
            .asReversed()
    }
    val sharedLinks = remember(messages) {
        messages.asReversed().flatMap { m ->
            GROUP_LINK_FINDER.findAll(m.text).map { it.value to m.createdAtMs }.toList()
        }
    }
    val starredMessages = remember(messages) {
        messages.filter { it.isStarred && !it.isDeleted }.asReversed()
    }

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

    fun reload() {
        scope.launch {
            if (detail == null) {
                val cachedGroup = runCatching { container.db.getGroup(groupId) }.getOrNull()
                val cachedMembers = runCatching { container.db.getGroupMembers(groupId) }.getOrDefault(emptyList())
                if (cachedGroup != null) {
                    detail = GroupDetail(group = cachedGroup, members = cachedMembers)
                    contactAvatars = cachedMembers.associate { m ->
                        m.userId to (m.avatarUrl?.takeIf { it.isNotBlank() }
                            ?: runCatching { container.db.getContact(m.userId)?.avatarUrl }.getOrNull())
                    }
                    loading = false
                } else {
                    loading = true
                }
            }
            error = null
            runCatching { container.groupRepo.fetchGroupDetail(groupId) }
                .onSuccess { d ->
                    val myId = container.vault.currentUser?.id
                    if (!myId.isNullOrBlank() && d.members.none { it.userId == myId }) {
                        container.chatEngine.setRestriction(
                            ChatMessage.groupConversationId(groupId),
                            ChatRestriction.NOT_GROUP_MEMBER,
                        )
                        error = "You are no longer a member of this group"
                        detail = null
                        loading = false
                        return@onSuccess
                    }
                    detail = d
                    loading = false
                    contactAvatars = d.members.associate { m ->
                        m.userId to (m.avatarUrl?.takeIf { it.isNotBlank() }
                            ?: runCatching { container.db.getContact(m.userId)?.avatarUrl }.getOrNull())
                    }
                }
                .onFailure { err ->
                    val apiErr = err as? PiccioApiException
                    if (apiErr?.statusCode == 403 ||
                        apiErr?.code == "forbidden" ||
                        apiErr?.code == "not_group_member"
                    ) {
                        container.chatEngine.setRestriction(
                            ChatMessage.groupConversationId(groupId),
                            ChatRestriction.NOT_GROUP_MEMBER,
                        )
                        error = "You are no longer a member of this group"
                        detail = null
                    } else if (detail == null) {
                        val msg = err.message.orEmpty().lowercase()
                        val isOffline = msg.contains("unable to reach") ||
                            msg.contains("internet") ||
                            msg.contains("network") ||
                            msg.contains("timeout") ||
                            msg.contains("connect")
                        if (!isOffline) {
                            error = err.message
                        }
                    }
                    loading = false
                }
        }
    }

    LaunchedEffect(groupId) { reload() }

    LaunchedEffect(groupId) {
        container.groupRepo.groupUpdated.collect { updatedId ->
            if (updatedId == groupId) reload()
        }
    }

    fun handleSelectedAvatarUri(uri: Uri) {
        scope.launch {
            uploadingAvatar = true
            runCatching {
                val jpegBytes = withContext(Dispatchers.IO) { compressGroupAvatarJpeg(context, uri) }
                container.groupRepo.uploadGroupAvatar(groupId, jpegBytes)
            }.onSuccess {
                onShowMessage("Group photo updated")
                reload()
            }.onFailure { err ->
                onShowMessage("Group photo upload failed: ${err.message}")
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

    fun launchGroupAvatarCamera() {
        runCatching {
            val file = File(context.cacheDir, "grp_cam_${System.currentTimeMillis()}.jpg")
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
        if (granted) launchGroupAvatarCamera() else galleryLauncher.launch("image/*")
    }

    if (pickingMember) {
        UserSearchScreen(
            container = container,
            onBack = { pickingMember = false },
            onSelectUser = { user ->
                pickingMember = false
                if (detail?.members?.any { it.userId == user.id } == true) {
                    onShowMessage("${user.bestName} is already in this group")
                    return@UserSearchScreen
                }
                scope.launch {
                    runCatching { container.groupRepo.addMember(groupId, user.id) }
                        .onSuccess {
                            onShowMessage("Added ${user.bestName} & shared Sender Key")
                            reload()
                        }
                        .onFailure { err ->
                            val raw = err.message ?: "Could not add member"
                            val lower = raw.lowercase()
                            val friendly = when {
                                lower.contains("blocked") -> "You cannot add ${user.bestName} due to block settings."
                                lower.contains("friend") || lower.contains("policy") || lower.contains("forbidden") ->
                                    "${user.bestName}'s privacy settings don't allow adding them to groups."
                                else -> "Add failed: $raw"
                            }
                            onShowMessage(friendly)
                        }
                }
            },
        )
        return
    }

    val myId = container.vault.currentUser?.id
    val amAdmin = detail?.members?.any { it.userId == myId && it.isAdmin } == true
    val canEditInfo = amAdmin || detail?.group?.editInfoPolicy.equals("all", ignoreCase = true)
    val canAddMembers = amAdmin || detail?.group?.addMemberPolicy.equals("all", ignoreCase = true)

    fun saveGroupPatch(
        name: String? = null,
        description: String? = null,
        editInfoPolicy: String? = null,
        sendMessagePolicy: String? = null,
        addMemberPolicy: String? = null,
        successMsg: String = "Group updated",
    ) {
        if (saving) return
        scope.launch {
            saving = true
            runCatching {
                container.groupRepo.updateGroup(
                    groupId = groupId,
                    name = name,
                    description = description,
                    editInfoPolicy = editInfoPolicy,
                    sendMessagePolicy = sendMessagePolicy,
                    addMemberPolicy = addMemberPolicy,
                )
            }.onSuccess {
                onShowMessage(successMsg)
                reload()
            }.onFailure { err ->
                onShowMessage("Update failed: ${err.message}")
            }
            saving = false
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
                    text = "Group info",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.Center),
                )
                Box(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    if (saving) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 10.dp)
                                .size(17.dp),
                            color = PiccioColors.SoftActionIcon,
                            strokeWidth = 2.dp,
                        )
                    } else if (canEditInfo && detail != null) {
                        Text(
                            text = "Edit",
                            color = PiccioColors.SoftActionIcon,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showEditInfoDialog = true }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    loading && detail == null -> CircularProgressIndicator(
                        color = PiccioColors.SoftActionIcon,
                        strokeWidth = 2.dp,
                        modifier = Modifier.align(Alignment.Center),
                    )

                    error != null && detail == null -> Text(
                        text = error!!,
                        color = PiccioColors.DarkTextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                    )

                    detail != null -> {
                        val d = detail!!
                        val groupAvatarUrl = d.group.avatarUrl?.takeIf { it.isNotBlank() }
                        val permSummary = buildString {
                            append(if (d.group.sendMessagePolicy.equals("admins", true)) "Admins send" else "Everyone sends")
                            append(" • ")
                            append(if (d.group.addMemberPolicy.equals("admins", true)) "Admins add" else "Everyone adds")
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            // 1. Compact Header & Slim Action Pills
                            item(key = "group_header") {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(86.dp)
                                            .bouncyClick(pressedScale = 0.95f) {
                                                if (uploadingAvatar) return@bouncyClick
                                                if (canEditInfo) showAvatarSheet = true
                                                else if (groupAvatarUrl != null) showFullGroupAvatar = true
                                            },
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(84.dp)
                                                .align(Alignment.Center)
                                                .clip(CircleShape)
                                                .background(groupAvatarBrush(d.group.id)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = groupInitials(d.group.name),
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 28.sp,
                                            )
                                            if (groupAvatarUrl != null) {
                                                AsyncImage(
                                                    model = groupAvatarUrl,
                                                    contentDescription = d.group.name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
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
                                                        modifier = Modifier.size(22.dp),
                                                        color = Color.White,
                                                        strokeWidth = 2.dp,
                                                    )
                                                }
                                            }
                                        }
                                        if (canEditInfo) {
                                            Box(
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .align(Alignment.BottomEnd)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF262930))
                                                    .border(1.5.dp, Color(0xFF0A0C10), CircleShape),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.PhotoCamera,
                                                    contentDescription = "Change Group Photo",
                                                    tint = PiccioColors.SoftActionIcon,
                                                    modifier = Modifier.size(12.dp),
                                                )
                                            }
                                        }
                                    }

                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = d.group.name,
                                        color = Color.White,
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "Group • ${d.members.size} participants",
                                        color = PiccioColors.DarkTextSecondary,
                                        fontSize = 12.5.sp,
                                    )
                                    if (!d.group.description.isNullOrBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = d.group.description,
                                            color = Color(0xFFB5BCC9),
                                            fontSize = 13.sp,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                        )
                                    } else if (canEditInfo) {
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            text = "Add description",
                                            color = PiccioColors.DarkTextSecondary,
                                            fontSize = 12.5.sp,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { showEditInfoDialog = true }
                                                .padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }

                                    Spacer(Modifier.height(14.dp))

                                    // Slim 3-column iOS Quick Action Pills: Audio | Video | Add
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        GroupActionTile(
                                            icon = Icons.Outlined.Call,
                                            label = "Audio",
                                            onClick = { onStartGroupCall(d.group.id, d.group.name, CallType.AUDIO) },
                                            modifier = Modifier.weight(1f),
                                        )
                                        GroupActionTile(
                                            icon = Icons.Outlined.Videocam,
                                            label = "Video",
                                            onClick = { onStartGroupCall(d.group.id, d.group.name, CallType.VIDEO) },
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (canAddMembers) {
                                            GroupActionTile(
                                                icon = Icons.Outlined.PersonAdd,
                                                label = "Add",
                                                onClick = { pickingMember = true },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                }
                            }

                            // 2. Shared Media, Docs, Links & Starred (matches ContactInfoScreen)
                            item(key = "group_shared_content") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF14161B)),
                                ) {
                                    GroupInfoCountRow(
                                        icon = Icons.Outlined.Image,
                                        label = "Photos & Media",
                                        trailingCount = photoMessages.size,
                                        onClick = { mediaSheetInitialTab = 0 },
                                    )
                                    if (photoMessages.isNotEmpty()) {
                                        LazyRow(
                                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            items(photoMessages.take(10), key = { it.id }) { msg ->
                                                val localFile = msg.media?.localPath?.let { File(it) }?.takeIf { it.exists() }
                                                Box(
                                                    modifier = Modifier
                                                        .size(54.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(Color(0xFF22252C))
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
                                                            tint = PiccioColors.SoftActionIcon,
                                                            modifier = Modifier.size(20.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 46.dp),
                                        thickness = 0.5.dp,
                                        color = Color.White.copy(alpha = 0.07f),
                                    )
                                    GroupInfoCountRow(
                                        icon = Icons.AutoMirrored.Rounded.InsertDriveFile,
                                        label = "Documents & Voice",
                                        trailingCount = docAndAudioMessages.size,
                                        onClick = { mediaSheetInitialTab = 1 },
                                    )
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 46.dp),
                                        thickness = 0.5.dp,
                                        color = Color.White.copy(alpha = 0.07f),
                                    )
                                    GroupInfoCountRow(
                                        icon = Icons.Outlined.Link,
                                        label = "Links",
                                        trailingCount = sharedLinks.size,
                                        onClick = { mediaSheetInitialTab = 2 },
                                    )
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 46.dp),
                                        thickness = 0.5.dp,
                                        color = Color.White.copy(alpha = 0.07f),
                                    )
                                    GroupInfoCountRow(
                                        icon = Icons.Rounded.StarOutline,
                                        label = "Starred Messages",
                                        trailingCount = starredMessages.size,
                                        onClick = { mediaSheetInitialTab = 3 },
                                    )
                                }
                            }

                            // 3. Compact Group Settings Card (Permissions sheet + Encryption)
                            item(key = "group_settings_card") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF14161B)),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { showPermissionsSheet = true }
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AdminPanelSettings,
                                            contentDescription = null,
                                            tint = PiccioColors.SoftActionIcon,
                                            modifier = Modifier.size(19.dp),
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Group Permissions",
                                                color = Color.White,
                                                fontSize = 14.5.sp,
                                            )
                                            Text(
                                                text = permSummary,
                                                color = PiccioColors.DarkTextSecondary,
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = null,
                                            tint = PiccioColors.DarkTextSecondary.copy(alpha = 0.6f),
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }

                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 46.dp),
                                        thickness = 0.5.dp,
                                        color = Color.White.copy(alpha = 0.07f),
                                    )

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Lock,
                                            contentDescription = null,
                                            tint = PiccioColors.SoftActionIcon,
                                            modifier = Modifier.size(19.dp),
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Encryption",
                                                color = Color.White,
                                                fontSize = 14.5.sp,
                                            )
                                            Text(
                                                text = "Signal Sender Keys & SFrame E2EE",
                                                color = PiccioColors.DarkTextSecondary,
                                                fontSize = 11.5.sp,
                                            )
                                        }
                                    }
                                }
                            }

                            // 4. Compact Members Section
                            item(key = "members_card") {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "${d.members.size} PARTICIPANTS",
                                            color = PiccioColors.DarkTextSecondary,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            letterSpacing = 0.5.sp,
                                        )
                                        if (canAddMembers) {
                                            Text(
                                                text = "+ Add",
                                                color = PiccioColors.SoftActionIcon,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { pickingMember = true }
                                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color(0xFF14161B)),
                                    ) {
                                        d.members.forEachIndexed { idx, m ->
                                            if (idx > 0) {
                                                HorizontalDivider(
                                                    thickness = 0.5.dp,
                                                    color = Color.White.copy(alpha = 0.07f),
                                                    modifier = Modifier.padding(start = 60.dp),
                                                )
                                            }
                                            val isSelf = m.userId == myId
                                            val avatarUrl = m.avatarUrl?.takeIf { it.isNotBlank() }
                                                ?: contactAvatars[m.userId]?.takeIf { it.isNotBlank() }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable(enabled = amAdmin && !isSelf) {
                                                        selectedMemberForActions = m
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(36.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(0xFF22252C)),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    if (avatarUrl != null) {
                                                        AsyncImage(
                                                            model = avatarUrl,
                                                            contentDescription = m.bestName,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize(),
                                                        )
                                                    } else {
                                                        Text(
                                                            text = m.bestName.firstOrNull()?.uppercase() ?: "?",
                                                            color = Color.White,
                                                            fontWeight = FontWeight.SemiBold,
                                                            fontSize = 14.sp,
                                                        )
                                                    }
                                                }
                                                Spacer(Modifier.width(10.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = if (isSelf) "${m.bestName} (You)" else m.bestName,
                                                        color = Color.White,
                                                        fontSize = 14.5.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = "@${m.username}",
                                                        color = PiccioColors.DarkTextSecondary,
                                                        fontSize = 11.5.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                if (m.isAdmin) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(Color.White.copy(alpha = 0.08f))
                                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                                    ) {
                                                        Text(
                                                            text = "Admin",
                                                            fontSize = 10.5.sp,
                                                            color = PiccioColors.SoftActionIcon,
                                                            fontWeight = FontWeight.Medium,
                                                        )
                                                    }
                                                } else if (amAdmin && !isSelf) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.ChevronRight,
                                                        contentDescription = null,
                                                        tint = PiccioColors.DarkTextSecondary.copy(alpha = 0.5f),
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // 5. Slim Exit Group Row
                            item(key = "leave_group") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF14161B))
                                        .clickable { confirmLeave = true }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                                        contentDescription = null,
                                        tint = PiccioColors.Danger,
                                        modifier = Modifier.size(19.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = "Exit Group",
                                        color = PiccioColors.Danger,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }

                            item(key = "bottom_pad") { Spacer(Modifier.height(10.dp)) }
                        }
                    }
                }
            }
        }
    }

    // Minimal Dark iOS Group Permissions Sheet
    if (showPermissionsSheet && detail != null) {
        val d = detail!!
        ModalBottomSheet(
            onDismissRequest = { showPermissionsSheet = false },
            containerColor = Color(0xFA14161B),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            dragHandle = { MinimalGroupDragHandle() },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Group Permissions",
                    color = Color.White,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF1A1D24))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GroupPolicyRow(
                        title = "Send Messages",
                        selectedValue = d.group.sendMessagePolicy,
                        options = listOf("all" to "Everyone", "admins" to "Admins Only"),
                        editable = amAdmin && !saving,
                        onSelect = { next ->
                            saveGroupPatch(
                                sendMessagePolicy = next,
                                successMsg = "Send permission updated",
                            )
                        },
                    )
                    GroupPolicyRow(
                        title = "Edit Group Info",
                        selectedValue = d.group.editInfoPolicy,
                        options = listOf("admins" to "Admins Only", "all" to "Everyone"),
                        editable = amAdmin && !saving,
                        onSelect = { next ->
                            saveGroupPatch(
                                editInfoPolicy = next,
                                successMsg = "Edit info permission updated",
                            )
                        },
                    )
                    GroupPolicyRow(
                        title = "Add Members",
                        selectedValue = d.group.addMemberPolicy,
                        options = listOf("admins" to "Admins Only", "all" to "Everyone"),
                        editable = amAdmin && !saving,
                        onSelect = { next ->
                            saveGroupPatch(
                                addMemberPolicy = next,
                                successMsg = "Add member permission updated",
                            )
                        },
                    )
                }
                if (!amAdmin) {
                    Text(
                        text = "Only group admins can change these settings.",
                        color = PiccioColors.DarkTextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
        }
    }

    // Minimal Dark iOS Group Photo Bottom Sheet
    val groupAvatar = detail?.group?.avatarUrl?.takeIf { it.isNotBlank() }
    if (showAvatarSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAvatarSheet = false },
            containerColor = Color(0xFA14161B),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            dragHandle = { MinimalGroupDragHandle() },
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
                    text = "Group Photo",
                    color = Color.White,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF1A1D24)),
                ) {
                    if (groupAvatar != null) {
                        SheetActionRow(
                            icon = Icons.Rounded.Visibility,
                            label = "View Photo",
                            tint = Color.White,
                            onClick = {
                                showAvatarSheet = false
                                showFullGroupAvatar = true
                            },
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 46.dp),
                            thickness = 0.5.dp,
                            color = Color.White.copy(alpha = 0.07f),
                        )
                    }
                    SheetActionRow(
                        icon = Icons.Rounded.Image,
                        label = "Choose from Photos",
                        tint = PiccioColors.SoftActionIcon,
                        onClick = {
                            showAvatarSheet = false
                            galleryLauncher.launch("image/*")
                        },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 46.dp),
                        thickness = 0.5.dp,
                        color = Color.White.copy(alpha = 0.07f),
                    )
                    SheetActionRow(
                        icon = Icons.Outlined.PhotoCamera,
                        label = "Take Photo",
                        tint = Color.White,
                        onClick = {
                            showAvatarSheet = false
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                PackageManager.PERMISSION_GRANTED
                            ) {
                                launchGroupAvatarCamera()
                            } else {
                                cameraPermLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                    )
                    if (groupAvatar != null) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 46.dp),
                            thickness = 0.5.dp,
                            color = Color.White.copy(alpha = 0.07f),
                        )
                        SheetActionRow(
                            icon = Icons.Outlined.DeleteOutline,
                            label = "Remove Photo",
                            tint = PiccioColors.Danger,
                            onClick = {
                                showAvatarSheet = false
                                scope.launch {
                                    uploadingAvatar = true
                                    runCatching { container.groupRepo.deleteGroupAvatar(groupId) }
                                        .onSuccess {
                                            onShowMessage("Group photo removed")
                                            reload()
                                        }
                                        .onFailure { onShowMessage("Failed: ${it.message}") }
                                    uploadingAvatar = false
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    // Edit Group Name & Description Dialog
    if (showEditInfoDialog && detail != null) {
        var nameInput by remember(detail) { mutableStateOf(detail!!.group.name) }
        var descInput by remember(detail) { mutableStateOf(detail!!.group.description.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showEditInfoDialog = false },
            containerColor = PiccioColors.DarkCard,
            title = { Text("Edit Group Info", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Group Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = descInput,
                        onValueChange = { descInput = it },
                        label = { Text("Description") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = nameInput.isNotBlank() && !saving,
                    onClick = {
                        showEditInfoDialog = false
                        saveGroupPatch(
                            name = nameInput.trim(),
                            description = descInput.trim(),
                            successMsg = "Group info updated",
                        )
                    },
                ) {
                    Text("Save", color = PiccioColors.IosBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditInfoDialog = false }) {
                    Text("Cancel", color = PiccioColors.DarkTextSecondary)
                }
            },
        )
    }

    // Admin Member Management Bottom Sheet (Minimal dark iOS)
    selectedMemberForActions?.let { target ->
        ModalBottomSheet(
            onDismissRequest = { selectedMemberForActions = null },
            containerColor = Color(0xFA14161B),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            dragHandle = { MinimalGroupDragHandle() },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.padding(start = 4.dp)) {
                    Text(
                        text = target.bestName,
                        color = Color.White,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "@${target.username}",
                        color = PiccioColors.DarkTextSecondary,
                        fontSize = 12.sp,
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF1A1D24)),
                ) {
                    SheetActionRow(
                        icon = Icons.Outlined.AdminPanelSettings,
                        label = if (target.isAdmin) "Dismiss as Admin" else "Make Group Admin",
                        tint = PiccioColors.SoftActionIcon,
                        onClick = {
                            selectedMemberForActions = null
                            val nextRole = if (target.isAdmin) "member" else "admin"
                            scope.launch {
                                runCatching {
                                    container.groupRepo.updateMemberRole(groupId, target.userId, nextRole)
                                }.onSuccess {
                                    onShowMessage(
                                        if (nextRole == "admin") "${target.bestName} is now a group admin"
                                        else "Dismissed ${target.bestName} as admin",
                                    )
                                    reload()
                                }.onFailure { onShowMessage("Role update failed: ${it.message}") }
                            }
                        },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 46.dp),
                        thickness = 0.5.dp,
                        color = Color.White.copy(alpha = 0.07f),
                    )
                    SheetActionRow(
                        icon = Icons.Rounded.RemoveCircleOutline,
                        label = "Remove from Group",
                        tint = PiccioColors.Danger,
                        onClick = {
                            selectedMemberForActions = null
                            scope.launch {
                                runCatching { container.groupRepo.removeMember(groupId, target.userId) }
                                    .onSuccess {
                                        onShowMessage("Removed ${target.bestName} & rotated Sender Keys")
                                        reload()
                                    }
                                    .onFailure { onShowMessage("Remove failed: ${it.message}") }
                            }
                        },
                    )
                }
            }
        }
    }

    // Shared Media, Docs, Links & Starred Sheet
    mediaSheetInitialTab?.let { startTab ->
        var mediaTab by remember(startTab) { mutableIntStateOf(startTab) }
        ModalBottomSheet(
            onDismissRequest = { mediaSheetInitialTab = null },
            containerColor = Color(0xFA14161B),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            dragHandle = { MinimalGroupDragHandle() },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .padding(horizontal = 16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .padding(3.dp),
                ) {
                    listOf("Media", "Docs", "Links", "Starred").forEachIndexed { idx, label ->
                        val selected = mediaTab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                                .clickable { mediaTab = idx }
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
                }

                Spacer(Modifier.height(12.dp))

                when (mediaTab) {
                    0 -> if (photoMessages.isEmpty()) {
                        GroupEmptyMediaHint("No shared photos yet")
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(photoMessages, key = { it.id }) { msg ->
                                val localFile = msg.media?.localPath?.let { File(it) }?.takeIf { it.exists() }
                                Box(
                                    modifier = Modifier
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF22252C))
                                        .clickable {
                                            mediaSheetInitialTab = null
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
                                            tint = PiccioColors.SoftActionIcon,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    1 -> if (docAndAudioMessages.isEmpty()) {
                        GroupEmptyMediaHint("No shared documents or voice notes yet")
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            docAndAudioMessages.forEach { msg ->
                                val m = msg.media ?: return@forEach
                                val dateStr = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
                                    .format(Date(msg.createdAtMs))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF1A1D24))
                                        .clickable { openAttachment(msg) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        if (msg.kind == MessageKind.AUDIO) Icons.Outlined.Mic
                                        else Icons.AutoMirrored.Rounded.InsertDriveFile,
                                        contentDescription = null,
                                        tint = PiccioColors.SoftActionIcon,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (msg.kind == MessageKind.AUDIO) "Voice message" else m.fileName,
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(dateStr, color = PiccioColors.DarkTextSecondary, fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }
                    }

                    2 -> if (sharedLinks.isEmpty()) {
                        GroupEmptyMediaHint("No shared links yet")
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            sharedLinks.forEach { (url, ts) ->
                                val dateStr = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
                                    .format(Date(ts))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF1A1D24))
                                        .clickable {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Outlined.Link,
                                        contentDescription = null,
                                        tint = PiccioColors.SoftActionIcon,
                                        modifier = Modifier.size(19.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = url,
                                            color = Color.White,
                                            fontSize = 13.5.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(dateStr, color = PiccioColors.DarkTextSecondary, fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }
                    }

                    else -> if (starredMessages.isEmpty()) {
                        GroupEmptyMediaHint("No starred messages in this group")
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            starredMessages.forEach { msg ->
                                val dateStr = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
                                    .format(Date(msg.createdAtMs))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF1A1D24))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Rounded.StarOutline,
                                        contentDescription = null,
                                        tint = Color(0xFFFFD60A),
                                        modifier = Modifier.size(19.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = msg.previewText.ifBlank { "Message" },
                                            color = Color.White,
                                            fontSize = 13.5.sp,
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

    if (showFullGroupAvatar && groupAvatar != null) {
        FullScreenPhotoViewer(
            imageUrl = groupAvatar,
            title = detail?.group?.name ?: "Group",
            subtitle = "Group photo",
            onDismiss = { showFullGroupAvatar = false },
        )
    }

    previewFile?.let { file ->
        FullScreenPhotoViewer(
            imageFile = file,
            title = detail?.group?.name ?: "Group",
            subtitle = "Shared photo",
            onDismiss = { previewFile = null },
        )
    }

    if (confirmLeave && myId != null) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            containerColor = PiccioColors.DarkCard,
            title = { Text("Exit Group?", color = Color.White) },
            text = {
                Text(
                    "You will leave this group and stop receiving its messages.",
                    color = PiccioColors.DarkTextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmLeave = false
                        scope.launch {
                            runCatching { container.groupRepo.removeMember(groupId, myId) }
                                .onSuccess { onLeftGroup() }
                                .onFailure { onShowMessage("Could not leave group: ${it.message}") }
                        }
                    },
                ) {
                    Text("Exit", color = PiccioColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = false }) {
                    Text("Cancel", color = PiccioColors.IosBlue)
                }
            },
        )
    }
}

@Composable
private fun MinimalGroupDragHandle() {
    Box(
        modifier = Modifier
            .padding(top = 10.dp, bottom = 8.dp)
            .size(width = 36.dp, height = 4.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.22f)),
    )
}

@Composable
private fun GroupInfoCountRow(
    icon: ImageVector,
    label: String,
    trailingCount: Int,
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
            text = label,
            fontSize = 14.5.sp,
            color = Color.White,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = if (trailingCount > 0) "$trailingCount" else "None",
            fontSize = 13.sp,
            color = PiccioColors.DarkTextSecondary,
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = PiccioColors.DarkTextSecondary.copy(alpha = 0.6f),
            modifier = Modifier.size(17.dp),
        )
    }
}

@Composable
private fun GroupEmptyMediaHint(message: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(message, color = PiccioColors.DarkTextSecondary, fontSize = 14.sp)
    }
}

@Composable
private fun GroupPolicyRow(
    title: String,
    selectedValue: String,
    options: List<Pair<String, String>>,
    editable: Boolean,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            color = Color(0xFFD1D6E0),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEach { (value, label) ->
                val selected = value.equals(selectedValue, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable(enabled = editable && !selected) { onSelect(value) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.White else PiccioColors.DarkTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetActionRow(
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
        Text(text = label, color = tint, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun GroupActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .bouncyClick(pressedScale = 0.94f, onClick = onClick)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF14161B))
            .padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = PiccioColors.SoftActionIcon,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

private fun compressGroupAvatarJpeg(context: Context, uri: Uri): ByteArray {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val minDim = min(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
    var sampleSize = 1
    while (minDim / (sampleSize * 2) >= 360) sampleSize *= 2

    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val decoded = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, decodeOpts)
    } ?: error("Unsupported image format")

    val side = min(decoded.width, decoded.height).coerceAtLeast(1)
    val x = (decoded.width - side) / 2
    val y = (decoded.height - side) / 2
    val square = Bitmap.createBitmap(decoded, x, y, side, side)
    if (square !== decoded) decoded.recycle()

    val scaled = if (side > 360) {
        Bitmap.createScaledBitmap(square, 360, 360, true).also {
            if (it !== square) square.recycle()
        }
    } else {
        square
    }

    var quality = 84
    var result: ByteArray
    do {
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        result = baos.toByteArray()
        quality -= 10
    } while (result.size > 460_000 && quality >= 35)
    scaled.recycle()
    return result
}
