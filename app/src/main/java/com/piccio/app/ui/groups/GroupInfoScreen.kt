package com.piccio.app.ui.groups

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.RemoveCircleOutline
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
import com.piccio.app.data.repository.ChatRestriction
import com.piccio.app.ui.chats.FullScreenPhotoViewer
import com.piccio.app.ui.chats.UserSearchScreen
import com.piccio.app.ui.chats.groupAvatarBrush
import com.piccio.app.ui.chats.groupInitials
import com.piccio.app.ui.theme.GlassAmbientBackground
import com.piccio.app.ui.theme.PiccioColors
import com.piccio.app.ui.theme.glassSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.min

/**
 * Full WhatsApp / iOS Dark Liquid Glass Group Info Screen:
 * - Tappable Group Photo (View, Choose from Photos, Take Photo, Remove Photo)
 * - Edit Group Name & Description (respecting edit_info_policy)
 * - Group Permissions Card (Edit Info, Send Messages, Add Members)
 * - 3 Frosted Action Tiles: Audio | Video | Add (respecting add_member_policy)
 * - Members list with real profile avatars, Admin badges, Promote/Demote Admin & Remove Member
 * - Live sync via WS `group.updated`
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

    var contactAvatars by remember(groupId) { mutableStateOf<Map<String, String?>>(emptyMap()) }
    var detail by remember { mutableStateOf<GroupDetail?>(null) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var uploadingAvatar by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    var pickingMember by remember { mutableStateOf(false) }
    var showFullGroupAvatar by remember { mutableStateOf(false) }
    var showAvatarSheet by remember { mutableStateOf(false) }
    var showEditInfoDialog by remember { mutableStateOf(false) }
    var selectedMemberForActions by remember { mutableStateOf<GroupMember?>(null) }
    var confirmLeave by remember { mutableStateOf(false) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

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
                        // Offline with no cached copy yet: hide harsh server error message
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
            // Minimal iOS Top Bar with Edit action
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
                    Text("Back", color = PiccioColors.IosBlue, fontSize = 16.sp)
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = "Group info",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                Box(modifier = Modifier.width(68.dp), contentAlignment = Alignment.CenterEnd) {
                    if (saving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = PiccioColors.IosBlue,
                            strokeWidth = 2.dp,
                        )
                    } else if (canEditInfo && detail != null) {
                        Text(
                            text = "Edit",
                            color = PiccioColors.IosBlue,
                            fontSize = 16.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showEditInfoDialog = true }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    loading && detail == null -> CircularProgressIndicator(
                        color = PiccioColors.IosBlue,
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

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            // 1. Centered Group Avatar (with camera badge), Name & Description
                            item(key = "group_header") {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(100.dp)
                                            .clickable(enabled = !uploadingAvatar) {
                                                if (canEditInfo) showAvatarSheet = true
                                                else if (groupAvatarUrl != null) showFullGroupAvatar = true
                                            },
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(96.dp)
                                                .align(Alignment.Center)
                                                .clip(CircleShape)
                                                .background(groupAvatarBrush(d.group.id)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            // Always render monogram underneath so slow/failed image loads never show a blank dark circle
                                            Text(
                                                text = groupInitials(d.group.name),
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 32.sp,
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
                                                        modifier = Modifier.size(24.dp),
                                                        color = Color.White,
                                                        strokeWidth = 2.dp,
                                                    )
                                                }
                                            }
                                        }
                                        if (canEditInfo) {
                                            Box(
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .align(Alignment.BottomEnd)
                                                    .clip(CircleShape)
                                                    .background(PiccioColors.IosBlue),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.PhotoCamera,
                                                    contentDescription = "Change Group Photo",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(15.dp),
                                                )
                                            }
                                        }
                                    }

                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        text = d.group.name,
                                        color = Color.White,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = "Group • ${d.members.size} participants",
                                        color = PiccioColors.DarkTextSecondary,
                                        fontSize = 13.5.sp,
                                    )
                                    if (!d.group.description.isNullOrBlank()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = d.group.description,
                                            color = Color(0xFFB5BCC9),
                                            fontSize = 14.sp,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                        )
                                    } else if (canEditInfo) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = "Add group description",
                                            color = PiccioColors.IosBlue,
                                            fontSize = 13.5.sp,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { showEditInfoDialog = true }
                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }

                                    Spacer(Modifier.height(18.dp))

                                    // 3 Frosted Action Tiles: Audio | Video | Add
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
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

                            // 2. Group Permissions Card (editable by admins, visible to everyone)
                            item(key = "group_permissions") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .glassSurface(shape = RoundedCornerShape(18.dp))
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Outlined.AdminPanelSettings,
                                            contentDescription = null,
                                            tint = PiccioColors.IosBlue,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Group Permissions",
                                            color = Color.White,
                                            fontSize = 15.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }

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
                            }

                            // 3. Encryption Info Row
                            item(key = "group_e2ee") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .glassSurface(shape = RoundedCornerShape(16.dp))
                                        .padding(horizontal = 16.dp, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Encryption",
                                            color = Color.White,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        Text(
                                            text = "Messages use Signal Sender Keys; group calls use SFrame E2EE.",
                                            color = PiccioColors.DarkTextSecondary,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                        )
                                    }
                                }
                            }

                            // 4. Members Section Header
                            item(key = "members_header") {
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
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.6.sp,
                                    )
                                    if (canAddMembers) {
                                        Text(
                                            text = "+ Add Member",
                                            color = PiccioColors.IosBlue,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { pickingMember = true }
                                                .padding(horizontal = 6.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                            }

                            // 5. Members Grouped Glass Card (tappable by admins to promote/demote/remove)
                            item(key = "members_card") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .glassSurface(shape = RoundedCornerShape(18.dp)),
                                ) {
                                    d.members.forEachIndexed { idx, m ->
                                        if (idx > 0) {
                                            HorizontalDivider(
                                                thickness = 0.5.dp,
                                                color = Color.White.copy(alpha = 0.08f),
                                                modifier = Modifier.padding(start = 68.dp),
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
                                                .padding(horizontal = 14.dp, vertical = 11.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(42.dp)
                                                    .clip(CircleShape)
                                                    .background(PiccioColors.GlassAvatarNeutral),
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
                                                        fontSize = 16.sp,
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = if (isSelf) "${m.bestName} (You)" else m.bestName,
                                                    color = Color.White,
                                                    fontSize = 15.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = if (amAdmin && !isSelf) "@${m.username} • Tap to manage" else "@${m.username}",
                                                    color = PiccioColors.DarkTextSecondary,
                                                    fontSize = 12.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            if (m.isAdmin) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(PiccioColors.IosBlue.copy(alpha = 0.18f))
                                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                                ) {
                                                    Text(
                                                        text = "Admin",
                                                        fontSize = 11.sp,
                                                        color = PiccioColors.IosBlue,
                                                        fontWeight = FontWeight.SemiBold,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // 6. Exit Group Card
                            item(key = "leave_group") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .glassSurface(shape = RoundedCornerShape(16.dp))
                                        .clickable { confirmLeave = true }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                                        contentDescription = null,
                                        tint = PiccioColors.Danger,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Exit Group",
                                        color = PiccioColors.Danger,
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
    }

    // Group Photo Bottom Sheet (View / Choose / Camera / Remove)
    val groupAvatar = detail?.group?.avatarUrl?.takeIf { it.isNotBlank() }
    if (showAvatarSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAvatarSheet = false },
            containerColor = Color(0xF514171E),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Group Photo",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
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
                }
                SheetActionRow(
                    icon = Icons.Rounded.Image,
                    label = "Choose from Photos",
                    tint = PiccioColors.IosBlue,
                    onClick = {
                        showAvatarSheet = false
                        galleryLauncher.launch("image/*")
                    },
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
                Spacer(Modifier.height(18.dp))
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

    // Admin Member Management Bottom Sheet (Promote / Demote / Remove)
    selectedMemberForActions?.let { target ->
        ModalBottomSheet(
            onDismissRequest = { selectedMemberForActions = null },
            containerColor = Color(0xF514171E),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = target.bestName,
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "@${target.username}",
                    color = PiccioColors.DarkTextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
                SheetActionRow(
                    icon = Icons.Outlined.AdminPanelSettings,
                    label = if (target.isAdmin) "Dismiss as Admin" else "Make Group Admin",
                    tint = PiccioColors.IosBlue,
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
                Spacer(Modifier.height(18.dp))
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
private fun GroupPolicyRow(
    title: String,
    selectedValue: String,
    options: List<Pair<String, String>>,
    editable: Boolean,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(
            text = title,
            color = Color(0xFFD1D6E0),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(11.dp))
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
                        .background(if (selected) PiccioColors.IosBlue else Color.Transparent)
                        .clickable(enabled = editable && !selected) { onSelect(value) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.White else PiccioColors.DarkTextSecondary,
                        fontSize = 12.5.sp,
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
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(14.dp))
        Text(text = label, color = tint, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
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
            .glassSurface(shape = RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 13.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = PiccioColors.IosBlue,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.sp,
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
