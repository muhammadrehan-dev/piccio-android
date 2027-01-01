package com.piccio.app.ui.friends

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.piccio.app.core.di.AppContainer
import com.piccio.app.data.model.PublicUser
import com.piccio.app.data.repository.FriendItem
import com.piccio.app.ui.theme.GlassAmbientBackground
import com.piccio.app.ui.theme.PiccioColors
import kotlinx.coroutines.launch

@Composable
fun FriendsScreen(
    container: AppContainer,
    embeddedInTab: Boolean = false,
    onBack: () -> Unit = {},
    onOpenUserSearch: () -> Unit,
    onMessageFriend: (PublicUser) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val friends by container.socialRepo.friends.collectAsState()
    val incoming by container.socialRepo.incomingRequests.collectAsState()
    val outgoing by container.socialRepo.outgoingRequests.collectAsState()
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(if (incoming.isNotEmpty()) 1 else 0) }
    var searchQuery by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var confirmRemoveFriend by remember { mutableStateOf<FriendItem?>(null) }

    val filteredFriends = remember(friends, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) friends
        else friends.filter {
            it.bestName.contains(q, ignoreCase = true) ||
                it.username.contains(q, ignoreCase = true)
        }
    }

    LaunchedEffect(Unit) {
        loading = true
        runCatching { container.socialRepo.refreshFriends() }
        runCatching { container.socialRepo.refreshFriendRequests() }
        loading = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (!embeddedInTab) {
            GlassAmbientBackground(modifier = Modifier.fillMaxSize())
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .let { if (embeddedInTab) it else it.navigationBarsPadding() },
        ) {
            if (embeddedInTab) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Friends",
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFECEFF4),
                        letterSpacing = (-0.5).sp,
                    )
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.09f))
                            .clickable(onClick = onOpenUserSearch),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PersonAdd,
                            contentDescription = "Add Friend",
                            tint = PiccioColors.SoftActionIcon,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else {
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
                        text = "Friends",
                        color = Color(0xFFECEFF4),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.Center),
                    )
                    IconButton(
                        onClick = onOpenUserSearch,
                        modifier = Modifier.align(Alignment.CenterEnd),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PersonAdd,
                            contentDescription = "Add Friend",
                            tint = PiccioColors.SoftActionIcon,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // Minimal borderless iOS Segmented Tabs: Friends | Requests
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF14161B))
                    .padding(3.dp),
            ) {
                val tabs = listOf(
                    "Friends (${friends.size})",
                    if (incoming.isNotEmpty()) "Requests (${incoming.size})" else "Requests",
                )
                tabs.forEachIndexed { idx, label ->
                    val active = selectedTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) Color.White.copy(alpha = 0.13f) else Color.Transparent)
                            .clickable { selectedTab = idx }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = if (active) Color(0xFFECEFF4) else PiccioColors.DarkTextSecondary,
                            fontSize = 13.5.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (loading && friends.isEmpty() && incoming.isEmpty() && outgoing.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        color = PiccioColors.SoftActionIcon,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp),
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = if (embeddedInTab) 112.dp else 20.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (selectedTab == 0) {
                        if (friends.isNotEmpty()) {
                            item(key = "friends_search") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(38.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(Color(0xFF171A21))
                                        .padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Rounded.Search,
                                        contentDescription = "Search friends",
                                        tint = PiccioColors.DarkTextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(7.dp))
                                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                text = "Search friends",
                                                color = PiccioColors.DarkTextSecondary,
                                                fontSize = 14.sp,
                                                maxLines = 1,
                                            )
                                        }
                                        BasicTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            singleLine = true,
                                            textStyle = TextStyle(color = Color(0xFFECEFF4), fontSize = 14.sp),
                                            cursorBrush = SolidColor(PiccioColors.SoftActionIcon),
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    if (searchQuery.isNotEmpty()) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Clear",
                                            tint = PiccioColors.DarkTextSecondary,
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { searchQuery = "" },
                                        )
                                    }
                                }
                            }
                        }

                        if (filteredFriends.isEmpty()) {
                            item(key = "no_friends") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF14161B))
                                        .padding(vertical = 24.dp, horizontal = 20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.07f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PersonAdd,
                                            contentDescription = null,
                                            tint = PiccioColors.SoftActionIcon,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = if (friends.isEmpty()) "No friends yet" else "No matching friends",
                                        color = Color(0xFFECEFF4),
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = if (friends.isEmpty()) {
                                            "Enter someone's exact @username to add them."
                                        } else {
                                            "Try a different name or username."
                                        },
                                        color = PiccioColors.DarkTextSecondary,
                                        fontSize = 12.5.sp,
                                    )
                                    if (friends.isEmpty()) {
                                        Spacer(Modifier.height(14.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(11.dp))
                                                .background(Color(0xFF1E4F5E))
                                                .clickable(onClick = onOpenUserSearch)
                                                .padding(horizontal = 18.dp, vertical = 9.dp),
                                        ) {
                                            Text(
                                                text = "Find by @username",
                                                color = Color(0xFFECEFF4),
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            item(key = "friends_card") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF14161B)),
                                ) {
                                    filteredFriends.forEachIndexed { idx, friend ->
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
                                                .clickable { onMessageFriend(friend.toPublicUser()) }
                                                .padding(horizontal = 14.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(modifier = Modifier.size(38.dp)) {
                                                FriendAvatarCircle(
                                                    name = friend.bestName,
                                                    avatarUrl = friend.avatarUrl,
                                                    size = 38.dp,
                                                )
                                                if (friend.isOnline) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(10.dp)
                                                            .align(Alignment.BottomEnd)
                                                            .clip(CircleShape)
                                                            .background(Color(0xFF30D158))
                                                            .border(1.8.dp, Color(0xFF14161B), CircleShape),
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = friend.bestName,
                                                    color = Color(0xFFECEFF4),
                                                    fontSize = 14.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = if (friend.isOnline) "Online • @${friend.username}" else "@${friend.username}",
                                                    color = if (friend.isOnline) Color(0xFF30D158) else PiccioColors.DarkTextSecondary,
                                                    fontSize = 11.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Spacer(Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.07f))
                                                    .clickable { onMessageFriend(friend.toPublicUser()) },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.ChatBubbleOutline,
                                                    contentDescription = "Message",
                                                    tint = PiccioColors.SoftActionIcon,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                            Spacer(Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.05f))
                                                    .clickable { confirmRemoveFriend = friend },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.PersonRemove,
                                                    contentDescription = "Remove Friend",
                                                    tint = PiccioColors.DarkTextSecondary,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Requests Tab — Clean minimal iOS request rows
                        item(key = "incoming_header") {
                            Text(
                                text = "INCOMING (${incoming.size})",
                                color = PiccioColors.DarkTextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.5.sp,
                                modifier = Modifier.padding(start = 4.dp, top = 2.dp),
                            )
                        }

                        if (incoming.isEmpty()) {
                            item(key = "no_incoming") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF14161B))
                                        .padding(horizontal = 16.dp, vertical = 18.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "No incoming friend requests",
                                        color = PiccioColors.DarkTextSecondary,
                                        fontSize = 13.sp,
                                    )
                                }
                            }
                        } else {
                            item(key = "incoming_card") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF14161B)),
                                ) {
                                    incoming.forEachIndexed { idx, req ->
                                        if (idx > 0) {
                                            HorizontalDivider(
                                                thickness = 0.5.dp,
                                                color = Color.White.copy(alpha = 0.06f),
                                                modifier = Modifier.padding(start = 62.dp),
                                            )
                                        }
                                        val isBusy = busyId == req.requestId
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 11.dp),
                                            verticalAlignment = Alignment.Top,
                                        ) {
                                            FriendAvatarCircle(
                                                name = req.bestName,
                                                avatarUrl = req.avatarUrl,
                                                size = 40.dp,
                                            )
                                            Spacer(Modifier.width(11.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = req.bestName,
                                                    color = Color(0xFFECEFF4),
                                                    fontSize = 14.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (req.username.isNotBlank()) {
                                                    Text(
                                                        text = "@${req.username}",
                                                        color = PiccioColors.DarkTextSecondary,
                                                        fontSize = 12.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                Spacer(Modifier.height(9.dp))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(33.dp)
                                                            .clip(RoundedCornerShape(9.dp))
                                                            .background(Color(0xFF1E4F5E))
                                                            .clickable(enabled = !isBusy) {
                                                                scope.launch {
                                                                    busyId = req.requestId
                                                                    runCatching { container.socialRepo.acceptFriendRequest(req.requestId) }
                                                                        .onSuccess { onShowMessage("You and ${req.bestName} are now friends") }
                                                                        .onFailure { onShowMessage("Failed: ${it.message}") }
                                                                    busyId = null
                                                                }
                                                            },
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Text(
                                                            text = if (isBusy) "..." else "Accept",
                                                            color = Color(0xFFECEFF4),
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                        )
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(33.dp)
                                                            .clip(RoundedCornerShape(9.dp))
                                                            .background(Color.White.copy(alpha = 0.08f))
                                                            .clickable(enabled = !isBusy) {
                                                                scope.launch {
                                                                    busyId = req.requestId
                                                                    runCatching { container.socialRepo.declineFriendRequest(req.requestId) }
                                                                        .onSuccess { onShowMessage("Declined request") }
                                                                        .onFailure { onShowMessage("Failed: ${it.message}") }
                                                                    busyId = null
                                                                }
                                                            },
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Text(
                                                            text = "Decline",
                                                            color = Color(0xFFD6DBE4),
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.Medium,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (outgoing.isNotEmpty()) {
                            item(key = "outgoing_header") {
                                Text(
                                    text = "SENT (${outgoing.size})",
                                    color = PiccioColors.DarkTextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 0.5.sp,
                                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                                )
                            }
                            item(key = "outgoing_card") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF14161B)),
                                ) {
                                    outgoing.forEachIndexed { idx, req ->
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
                                                .padding(horizontal = 14.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            FriendAvatarCircle(req.bestName, req.avatarUrl, size = 36.dp)
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = req.bestName,
                                                    color = Color(0xFFECEFF4),
                                                    fontSize = 14.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (req.username.isNotBlank()) {
                                                    Text(
                                                        text = "@${req.username}",
                                                        color = PiccioColors.DarkTextSecondary,
                                                        fontSize = 11.5.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = "Pending",
                                                color = PiccioColors.DarkTextSecondary,
                                                fontSize = 12.sp,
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

    confirmRemoveFriend?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmRemoveFriend = null },
            containerColor = PiccioColors.DarkCard,
            title = { Text("Remove ${target.bestName}?", color = Color(0xFFECEFF4)) },
            text = {
                Text(
                    "They will be removed from your friends list.",
                    color = PiccioColors.DarkTextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRemoveFriend = null
                        scope.launch {
                            runCatching { container.socialRepo.removeFriend(target.userId) }
                                .onSuccess { onShowMessage("Removed ${target.bestName}") }
                                .onFailure { onShowMessage("Failed: ${it.message}") }
                        }
                    },
                ) {
                    Text("Remove", color = PiccioColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoveFriend = null }) {
                    Text("Cancel", color = PiccioColors.DarkTextSecondary)
                }
            },
        )
    }
}

@Composable
private fun FriendAvatarCircle(
    name: String,
    avatarUrl: String?,
    size: Dp = 38.dp,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(0xFF22252C)),
        contentAlignment = Alignment.Center,
    ) {
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = name.firstOrNull()?.uppercase() ?: "?",
                color = Color(0xFFECEFF4),
                fontWeight = FontWeight.SemiBold,
                fontSize = (size.value * 0.36f).sp,
            )
        }
    }
}
