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
                    text = "Privacy",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                Box(modifier = Modifier.width(74.dp), contentAlignment = Alignment.CenterEnd) {
                    if (loading || savingPolicy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = PiccioColors.IosBlue,
                            strokeWidth = 2.dp,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // 1. Who can message & call me
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassSurface(shape = RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Messages & Calls",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Who can send you 1:1 messages and call you",
                                color = PiccioColors.DarkTextSecondary,
                                fontSize = 12.5.sp,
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
                        .glassSurface(shape = RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.GroupAdd,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Groups",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Who can add you to group chats",
                                color = PiccioColors.DarkTextSecondary,
                                fontSize = 12.5.sp,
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
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier.padding(start = 6.dp, top = 4.dp),
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassSurface(shape = RoundedCornerShape(18.dp)),
                ) {
                    if (blockedUsers.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Block,
                                contentDescription = null,
                                tint = PiccioColors.DarkTextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "No blocked contacts",
                                color = PiccioColors.DarkTextSecondary,
                                fontSize = 14.5.sp,
                            )
                        }
                    } else {
                        blockedUsers.forEachIndexed { idx, blocked ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = Color.White.copy(alpha = 0.08f),
                                    modifier = Modifier.padding(start = 66.dp),
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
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
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 16.sp,
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = blocked.bestName,
                                        color = Color.White,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (blocked.username.isNotBlank()) {
                                        Text(
                                            text = "@${blocked.username}",
                                            color = PiccioColors.DarkTextSecondary,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                val isWorking = unblockingId == blocked.userId
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(PiccioColors.IosBlue.copy(alpha = 0.16f))
                                        .border(0.7.dp, PiccioColors.IosBlue.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                        .clickable(enabled = !isWorking) {
                                            scope.launch {
                                                unblockingId = blocked.userId
                                                runCatching { container.socialRepo.unblockUser(blocked.userId) }
                                                    .onSuccess { onShowMessage("Unblocked ${blocked.bestName}") }
                                                    .onFailure { onShowMessage("Unblock failed: ${it.message}") }
                                                unblockingId = null
                                            }
                                        }
                                        .padding(horizontal = 13.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = if (isWorking) "..." else "Unblock",
                                        color = PiccioColors.IosBlue,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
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
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (value, label) ->
            val selected = value.equals(selectedValue, ignoreCase = true)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected) PiccioColors.IosBlue else Color.Transparent)
                    .clickable(enabled = enabled) { onSelect(value) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (selected) Color.White else PiccioColors.DarkTextSecondary,
                    fontSize = 13.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}
