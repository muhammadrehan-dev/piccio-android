package com.piccio.app.ui.calls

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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.piccio.app.core.di.AppContainer
import com.piccio.app.data.model.CallLogEntry
import com.piccio.app.data.model.CallOutcome
import com.piccio.app.data.model.CallType
import com.piccio.app.data.model.ConversationSummary
import com.piccio.app.data.model.PublicUser
import com.piccio.app.ui.theme.PiccioColors
import com.piccio.app.ui.theme.glassSurface
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class CallSuggestionTarget(
    val id: String,
    val title: String,
    val subtitle: String,
    val avatarUrl: String?,
    val isGroup: Boolean,
    val peerUserId: String?,
    val groupId: String?,
)

@Composable
fun CallsHistoryScreen(
    container: AppContainer,
    conversations: List<ConversationSummary> = emptyList(),
) {
    val logs by container.db.observeCallLogs().collectAsState(initial = emptyList())
    // 0 = All, 1 = Missed
    var filterIndex by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var remoteUsers by remember { mutableStateOf<List<PublicUser>>(emptyList()) }
    val myId = container.vault.currentUser?.id

    // Privacy: only exact whole-username remote lookup when user types a username
    LaunchedEffect(searchQuery) {
        val cleaned = searchQuery.trim().removePrefix("@").trim()
        if (cleaned.isNotEmpty()) {
            delay(280L)
            remoteUsers = runCatching {
                container.authRepo.searchUsers(cleaned)
                    .filter { it.id != myId && it.username.equals(cleaned, ignoreCase = true) }
            }.getOrDefault(emptyList())
        } else {
            remoteUsers = emptyList()
        }
    }

    val filteredLogs = remember(logs, filterIndex, searchQuery) {
        val byFilter = if (filterIndex == 1) logs.filter { it.outcome == CallOutcome.MISSED } else logs
        val q = searchQuery.trim()
        if (q.isEmpty()) byFilter else byFilter.filter { it.title.contains(q, ignoreCase = true) }
    }

    val avatarByConversationId = remember(conversations) {
        conversations.associate { it.conversationId to it.avatarUrl }
    }

    // Build instant "Suggested to Call" targets from local chats + server suggestions
    val suggestions = remember(conversations, remoteUsers, searchQuery) {
        val q = searchQuery.trim()
        val fromConvs = conversations.map { c ->
            CallSuggestionTarget(
                id = c.conversationId,
                title = c.title,
                subtitle = if (c.isGroup) "Encrypted group call" else "Encrypted call",
                avatarUrl = c.avatarUrl,
                isGroup = c.isGroup,
                peerUserId = c.peerUserId,
                groupId = c.groupId,
            )
        }.filter { q.isEmpty() || it.title.contains(q, ignoreCase = true) }

        val existingPeers = fromConvs.mapNotNull { it.peerUserId }.toSet()
        val fromRemote = remoteUsers
            .filter { it.id !in existingPeers }
            .map { u ->
                CallSuggestionTarget(
                    id = "user_${u.id}",
                    title = u.bestName,
                    subtitle = "@${u.username}",
                    avatarUrl = u.avatarUrl,
                    isGroup = false,
                    peerUserId = u.id,
                    groupId = null,
                )
            }
        (fromConvs + fromRemote).take(10)
    }

    fun startCall(isGroup: Boolean, groupId: String?, peerUserId: String?, title: String, type: CallType) {
        if (isGroup && groupId != null) {
            container.callEngine.startOrJoinGroupCall(groupId, title, type)
        } else if (!peerUserId.isNullOrBlank()) {
            container.callEngine.startP2PCall(peerUserId, title, type)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        // Minimal iOS Top Header: Title + Segmented All / Missed pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Calls",
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                letterSpacing = (-0.5).sp,
            )
            // Compact iOS segmented pill (All | Missed)
            Row(
                modifier = Modifier
                    .glassSurface(
                        shape = RoundedCornerShape(16.dp),
                        fillColor = PiccioColors.GlassFillLight,
                        borderWidth = 0.7.dp,
                    )
                    .padding(3.dp),
            ) {
                CallsFilterSegment("All", selected = filterIndex == 0) { filterIndex = 0 }
                CallsFilterSegment("Missed", selected = filterIndex == 1) { filterIndex = 1 }
            }
        }

        // Minimal frosted search bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(40.dp)
                .glassSurface(
                    shape = RoundedCornerShape(12.dp),
                    fillColor = PiccioColors.GlassFillLight,
                )
                .padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.Search,
                contentDescription = null,
                tint = PiccioColors.DarkTextSecondary,
                modifier = Modifier.size(19.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = "Search calls or people",
                        color = PiccioColors.DarkTextSecondary,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                    cursorBrush = SolidColor(PiccioColors.IosBlue),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (searchQuery.isNotEmpty()) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Clear",
                    tint = PiccioColors.DarkTextSecondary,
                    modifier = Modifier
                        .size(17.dp)
                        .clickable { searchQuery = "" },
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Recent Calls grouped iOS section (when present)
            if (filteredLogs.isNotEmpty()) {
                item(key = "recent_header") {
                    Text(
                        text = if (filterIndex == 1) "MISSED" else "RECENT",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PiccioColors.DarkTextSecondary,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                item(key = "recent_card") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassSurface(shape = RoundedCornerShape(16.dp)),
                    ) {
                        filteredLogs.forEachIndexed { idx, entry ->
                            MinimalCallLogRow(
                                entry = entry,
                                avatarUrl = avatarByConversationId[entry.conversationId],
                                onVoice = { startCall(entry.isGroup, entry.groupId, entry.peerUserId, entry.title, CallType.AUDIO) },
                                onVideo = { startCall(entry.isGroup, entry.groupId, entry.peerUserId, entry.title, CallType.VIDEO) },
                            )
                            if (idx < filteredLogs.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 68.dp),
                                    thickness = 0.5.dp,
                                    color = Color.White.copy(alpha = 0.08f),
                                )
                            }
                        }
                    }
                }
            }

            // 2. Quick Call Suggestions (only on 'All' tab or when searching — 'Missed' shows strictly missed calls)
            val showSuggestions = (filterIndex == 0 || searchQuery.isNotBlank()) && suggestions.isNotEmpty()
            if (showSuggestions) {
                item(key = "suggested_header") {
                    Text(
                        text = "SUGGESTED",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PiccioColors.DarkTextSecondary,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                item(key = "suggested_card") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassSurface(shape = RoundedCornerShape(16.dp)),
                    ) {
                        suggestions.forEachIndexed { idx, target ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .glassSurface(
                                            shape = CircleShape,
                                            fillColor = PiccioColors.GlassAvatarNeutral,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (!target.avatarUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = target.avatarUrl,
                                            contentDescription = target.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(CircleShape),
                                        )
                                    } else if (target.isGroup) {
                                        Icon(
                                            Icons.Rounded.Groups,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    } else {
                                        Text(
                                            text = target.title.firstOrNull()?.uppercase() ?: "?",
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 16.sp,
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = target.title,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 15.5.sp,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = target.subtitle,
                                        fontSize = 12.5.sp,
                                        color = PiccioColors.DarkTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                // Blue strictly as subtle secondary action icons
                                IconButton(
                                    onClick = {
                                        startCall(target.isGroup, target.groupId, target.peerUserId, target.title, CallType.AUDIO)
                                    },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.Call,
                                        contentDescription = "Voice Call",
                                        tint = PiccioColors.IosBlue,
                                        modifier = Modifier.size(21.dp),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        startCall(target.isGroup, target.groupId, target.peerUserId, target.title, CallType.VIDEO)
                                    },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.Videocam,
                                        contentDescription = "Video Call",
                                        tint = PiccioColors.IosBlue,
                                        modifier = Modifier.size(23.dp),
                                    )
                                }
                            }
                            if (idx < suggestions.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 68.dp),
                                    thickness = 0.5.dp,
                                    color = Color.White.copy(alpha = 0.08f),
                                )
                            }
                        }
                    }
                }
            } else if (filteredLogs.isEmpty()) {
                item(key = "empty_calls") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 64.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .glassSurface(shape = RoundedCornerShape(18.dp))
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                        ) {
                            Icon(
                                imageVector = if (filterIndex == 1) Icons.AutoMirrored.Rounded.CallMissed else Icons.Outlined.Call,
                                contentDescription = null,
                                tint = if (filterIndex == 1) PiccioColors.Danger.copy(alpha = 0.85f) else PiccioColors.DarkTextSecondary,
                                modifier = Modifier.size(34.dp),
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = if (filterIndex == 1) "No missed calls" else "No recent calls",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (filterIndex == 1) {
                                    "You haven't missed any encrypted voice or video calls."
                                } else {
                                    "Search a username above to start an encrypted call."
                                },
                                color = PiccioColors.DarkTextSecondary,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CallsFilterSegment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(13.dp)
    Box(
        modifier = Modifier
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
                    mod
                }
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) Color.White else PiccioColors.DarkTextSecondary,
        )
    }
}

@Composable
private fun MinimalCallLogRow(
    entry: CallLogEntry,
    avatarUrl: String?,
    onVoice: () -> Unit,
    onVideo: () -> Unit,
) {
    val isRed = entry.outcome == CallOutcome.MISSED || entry.outcome == CallOutcome.REJECTED
    val iconColor = if (isRed) PiccioColors.Danger else PiccioColors.DarkTextSecondary
    val outcomeIcon = when (entry.outcome) {
        CallOutcome.INCOMING -> Icons.AutoMirrored.Rounded.CallReceived
        CallOutcome.OUTGOING -> Icons.AutoMirrored.Rounded.CallMade
        CallOutcome.MISSED -> Icons.AutoMirrored.Rounded.CallMissed
        CallOutcome.REJECTED -> Icons.Rounded.CallEnd
    }
    val outcomeLabel = when (entry.outcome) {
        CallOutcome.INCOMING -> "Incoming"
        CallOutcome.OUTGOING -> "Outgoing"
        CallOutcome.MISSED -> "Missed"
        CallOutcome.REJECTED -> "Rejected"
    }
    val durPart = when {
        entry.durationSeconds > 0 -> " • ${entry.formattedDuration}"
        entry.outcome == CallOutcome.OUTGOING -> " • No answer"
        else -> ""
    }
    val dateStr = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
        .format(Date(entry.createdAtMs))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .glassSurface(
                    shape = CircleShape,
                    fillColor = PiccioColors.GlassAvatarNeutral,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = entry.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
                )
            } else if (entry.isGroup) {
                Icon(Icons.Rounded.Groups, null, tint = Color.White, modifier = Modifier.size(20.dp))
            } else {
                Text(
                    entry.title.firstOrNull()?.uppercase() ?: "?",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                entry.title,
                fontWeight = FontWeight.Medium,
                fontSize = 15.5.sp,
                color = if (isRed) PiccioColors.Danger else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(outcomeIcon, null, tint = iconColor, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    "$outcomeLabel$durPart • $dateStr",
                    fontSize = 12.sp,
                    color = PiccioColors.DarkTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onVoice, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Outlined.Call, "Voice Call", tint = PiccioColors.IosBlue, modifier = Modifier.size(20.dp))
        }
        IconButton(onClick = onVideo, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Outlined.Videocam, "Video Call", tint = PiccioColors.IosBlue, modifier = Modifier.size(22.dp))
        }
    }
}
