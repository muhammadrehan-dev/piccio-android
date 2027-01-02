package com.piccio.app.ui.settings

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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.piccio.app.core.di.AppContainer
import com.piccio.app.ui.theme.GlassAmbientBackground
import com.piccio.app.ui.theme.PiccioColors
import com.piccio.app.ui.theme.glassSurface
import kotlinx.coroutines.launch

@Composable
fun PrivacySettingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val privacy by container.socialRepo.privacy.collectAsState()
    val blockedUsers by container.socialRepo.blockedUsers.collectAsState()
    val scope = rememberCoroutineScope()

    var loading by remember { mutableStateOf(false) }
    var savingPolicy by remember { mutableStateOf(false) }
    var unblockingId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        loading = true
        runCatching { container.socialRepo.refreshPrivacy() }
        runCatching { container.socialRepo.refreshBlocked() }
        loading = false
    }

    fun updatePolicies(groupPolicy: String, msgPolicy: String) {
        if (savingPolicy) return
        scope.launch {
            savingPolicy = true
            runCatching { container.socialRepo.updatePrivacy(groupPolicy, msgPolicy) }
                .onSuccess { onShowMessage("Privacy settings updated") }
                .onFailure { onShowMessage("Could not update privacy: ${it.message}") }
            savingPolicy = false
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
            // Minimal iOS Top Navigation Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .padding(horizontal = 6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onBack)
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = Color(0xFFECEFF4),
                        modifier = Modifier.size(26.dp),
                    )
                    Text("Profile", color = Color(0xFFECEFF4), fontSize = 15.sp)
                }
                Text(
                    text = "Privacy",
                    color = Color(0xFFECEFF4),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.Center),
                )
                if (loading || savingPolicy) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 10.dp)
                            .size(16.dp),
                        color = Color(0xFFD6DBE4),
                        strokeWidth = 2.dp,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 1. Who can message & call me
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF14161B))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = null,
                            tint = PiccioColors.SoftActionIcon,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Messages & Calls",
                                color = Color(0xFFECEFF4),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Who can send you 1:1 messages and call you",
                                color = PiccioColors.DarkTextSecondary,
                                fontSize = 12.sp,
                            )
                        }
                    }

                    PolicySegmentedRow(
                        options = listOf("everyone" to "Everyone", "friends" to "Friends Only"),
                        selectedValue = privacy.messagePolicy,
                        enabled = !savingPolicy,
                        onSelect = { next ->
                            if (next != privacy.messagePolicy) {
                                updatePolicies(privacy.groupAddPolicy, next)
                            }
                        },
                    )
                }

                // 2. Who can add me to groups
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF14161B))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.GroupAdd,
                            contentDescription = null,
                            tint = PiccioColors.SoftActionIcon,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Groups",
                                color = Color(0xFFECEFF4),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Who can add you to group chats",
                                color = PiccioColors.DarkTextSecondary,
                                fontSize = 12.sp,
                            )
                        }
                    }

                    PolicySegmentedRow(
                        options = listOf(
                            "everyone" to "Everyone",
                            "friends" to "Friends",
                            "nobody" to "Nobody",
                        ),
                        selectedValue = privacy.groupAddPolicy,
                        enabled = !savingPolicy,
                        onSelect = { next ->
                            if (next != privacy.groupAddPolicy) {
                                updatePolicies(next, privacy.messagePolicy)
                            }
                        },
                    )
                }

                // 3. Blocked Contacts
                Text(
                    text = "BLOCKED CONTACTS (${blockedUsers.size})",
                    color = PiccioColors.DarkTextSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier.padding(start = 6.dp, top = 2.dp),
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF14161B)),
                ) {
                    if (blockedUsers.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Block,
                                contentDescription = null,
                                tint = PiccioColors.DarkTextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "No blocked contacts",
                                color = PiccioColors.DarkTextSecondary,
                                fontSize = 14.sp,
                            )
                        }
                    } else {
                        blockedUsers.forEachIndexed { idx, blocked ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = Color.White.copy(alpha = 0.06f),
                                    modifier = Modifier.padding(start = 62.dp),
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF22252C)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (!blocked.avatarUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = blocked.avatarUrl,
                                            contentDescription = blocked.bestName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Text(
                                            text = blocked.bestName.firstOrNull()?.uppercase() ?: "?",
                                            color = Color(0xFFECEFF4),
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp,
                                        )
                                    }
                                }
                                Spacer(Modifier.width(11.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = blocked.bestName,
                                        color = Color(0xFFECEFF4),
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (blocked.username.isNotBlank()) {
                                        Text(
                                            text = "@${blocked.username}",
                                            color = PiccioColors.DarkTextSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                val isWorking = unblockingId == blocked.userId
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF242832))
                                        .clickable(enabled = !isWorking) {
                                            scope.launch {
                                                unblockingId = blocked.userId
                                                runCatching { container.socialRepo.unblockUser(blocked.userId) }
                                                    .onSuccess { onShowMessage("Unblocked ${blocked.bestName}") }
                                                    .onFailure { onShowMessage("Unblock failed: ${it.message}") }
                                                unblockingId = null
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = if (isWorking) "..." else "Unblock",
                                        color = Color(0xFFECEFF4),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "Blocked contacts cannot message you, call you, add you to groups, or see your online status and last seen.",
                    color = PiccioColors.DarkTextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun PolicySegmentedRow(
    options: List<Pair<String, String>>,
    selectedValue: String,
    enabled: Boolean,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0C0E13))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { (value, label) ->
            val selected = value.equals(selectedValue, ignoreCase = true)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) Color(0xFF282C36) else Color.Transparent)
                    .clickable(enabled = enabled) { onSelect(value) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (selected) Color(0xFFECEFF4) else PiccioColors.DarkTextSecondary,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}
