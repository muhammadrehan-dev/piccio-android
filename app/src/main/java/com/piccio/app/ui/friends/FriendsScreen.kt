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
import com.piccio.app.ui.theme.glassSurface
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
                        .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Friends",
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        letterSpacing = (-0.5).sp,
                    )
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(0x24FFFFFF))
                            .border(0.7.dp, Color.White.copy(alpha = 0.14f), CircleShape)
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
                        text = "Friends",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onOpenUserSearch) {
                        Icon(
                            imageVector = Icons.Rounded.PersonAdd,
                            contentDescription = "Add Friend",
                            tint = PiccioColors.SoftActionIcon,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }
            }

            // Minimal iOS Segmented Tabs: Friends | Requests
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.08f))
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
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (active) PiccioColors.GlassActiveNeutralFill else Color.Transparent)
                            .clickable { selectedTab = idx }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = if (active) Color.White else PiccioColors.DarkTextSecondary,
                            fontSize = 14.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (loading && friends.isEmpty() && incoming.isEmpty() && outgoing.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PiccioColors.IosBlue, strokeWidth = 2.dp)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 6.dp,
                        bottom = if (embeddedInTab) 112.dp else 20.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (selectedTab == 0) {
                        if (friends.isNotEmpty()) {
                            item(key = "friends_search") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(40.dp)
                                        .glassSurface(
                                            shape = RoundedCornerShape(13.dp),
                                            fillColor = PiccioColors.GlassFillLight,
                                        )
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Rounded.Search,
                                        contentDescription = "Search friends",
                                        tint = PiccioColors.DarkTextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                text = "Search friends",
                                                color = PiccioColors.DarkTextSecondary,
                                                fontSize = 14.5.sp,
                                                maxLines = 1,
                                            )
                                        }
                                        BasicTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            singleLine = true,
                                            textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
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
                                        .glassSurface(shape = RoundedCornerShape(20.dp))
                                        .padding(vertical = 28.dp, horizontal = 20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.08f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PersonAdd,
                                            contentDescription = null,
                                            tint = PiccioColors.SoftActionIcon,
                                            modifier = Modifier.size(25.dp),
                                        )
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        text = if (friends.isEmpty()) "No friends yet" else "No matching friends",
                                        color = Color.White,
                                        fontSize = 16.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Spacer(Modifier.height(5.dp))
                                    Text(
                                        text = if (friends.isEmpty()) {
                                            "Search people on Piccio to send a friend request."
                                        } else {
                                            "Try a different name or username."
                                        },
                                        color = PiccioColors.DarkTextSecondary,
                                        fontSize = 13.5.sp,
                                    )
                                    if (friends.isEmpty()) {
                                        Spacer(Modifier.height(16.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(PiccioColors.IosBlue)
                                                .clickable(onClick = onOpenUserSearch)
                                                .padding(horizontal = 20.dp, vertical = 10.dp),
                                        ) {
                                            Text(
                                                text = "Find People",
                                                color = Color.White,
                                                fontSize = 14.sp,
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
                                        .glassSurface(shape = RoundedCornerShape(20.dp)),
                                ) {
                                    filteredFriends.forEachIndexed { idx, friend ->
                                        if (idx > 0) {
                                            HorizontalDivider(
                                                thickness = 0.5.dp,
                                                color = Color.White.copy(alpha = 0.08f),
                                                modifier = Modifier.padding(start = 74.dp),
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onMessageFriend(friend.toPublicUser()) }
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(modifier = Modifier.size(48.dp)) {
                                                FriendAvatarCircle(
                                                    name = friend.bestName,
                                                    avatarUrl = friend.avatarUrl,
                                                    size = 48.dp,
                                                )
                                                if (friend.isOnline) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(13.dp)
                                                            .align(Alignment.BottomEnd)
                                                            .clip(CircleShape)
                                                            .background(Color(0xFF30D158))
                                                            .border(2.dp, Color(0xFF14161A), CircleShape),
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = friend.bestName,
                                                    color = Color.White,
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = if (friend.isOnline) "Online • @${friend.username}" else "@${friend.username}",
                                                    color = if (friend.isOnline) Color(0xFF30D158) else PiccioColors.DarkTextSecondary,
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Spacer(Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(PiccioColors.IosBlue.copy(alpha = 0.18f))
                                                    .clickable { onMessageFriend(friend.toPublicUser()) },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.ChatBubbleOutline,
                                                    contentDescription = "Message",
                                                    tint = PiccioColors.IosBlue,
                                                    modifier = Modifier.size(17.dp),
                                                )
                                            }
                                            Spacer(Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.07f))
                                                    .clickable { confirmRemoveFriend = friend },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.PersonRemove,
                                                    contentDescription = "Remove Friend",
                                                    tint = PiccioColors.DarkTextSecondary,
                                                    modifier = Modifier.size(17.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Requests Tab — Spacious iOS Request Cards (never wraps username!)
                        item(key = "incoming_header") {
                            Text(
                                text = "INCOMING REQUESTS (${incoming.size})",
                                color = PiccioColors.DarkTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.6.sp,
                                modifier = Modifier.padding(start = 6.dp, top = 2.dp),
                            )
                        }

                        if (incoming.isEmpty()) {
                            item(key = "no_incoming") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .glassSurface(shape = RoundedCornerShape(18.dp))
                                        .padding(horizontal = 16.dp, vertical = 20.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "No incoming friend requests",
                                        color = PiccioColors.DarkTextSecondary,
                                        fontSize = 14.sp,
                                    )
                                }
                            }
                        } else {
                            items(incoming.size, key = { "inc_${incoming[it].requestId}" }) { idx ->
                                val req = incoming[idx]
                                val isBusy = busyId == req.requestId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .glassSurface(shape = RoundedCornerShape(20.dp))
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    FriendAvatarCircle(
                                        name = req.bestName,
                                        avatarUrl = req.avatarUrl,
                                        size = 54.dp,
                                    )
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = req.bestName,
                                            color = Color.White,
                                            fontSize = 16.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (req.username.isNotBlank()) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = "@${req.username}",
                                                color = PiccioColors.DarkTextSecondary,
                                                fontSize = 13.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Spacer(Modifier.height(11.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(36.dp)
                                                    .clip(RoundedCornerShape(11.dp))
                                                    .background(PiccioColors.IosBlue)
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
                                                    color = Color.White,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(36.dp)
                                                    .clip(RoundedCornerShape(11.dp))
                                                    .background(Color.White.copy(alpha = 0.10f))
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
                                                    color = Color(0xFFDDE1EA),
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (outgoing.isNotEmpty()) {
                            item(key = "outgoing_header") {
                                Text(
                                    text = "SENT REQUESTS (${outgoing.size})",
                                    color = PiccioColors.DarkTextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.6.sp,
                                    modifier = Modifier.padding(start = 6.dp, top = 6.dp),
                                )
                            }
                            item(key = "outgoing_card") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .glassSurface(shape = RoundedCornerShape(18.dp)),
                                ) {
                                    outgoing.forEachIndexed { idx, req ->
                                        if (idx > 0) {
                                            HorizontalDivider(
                                                thickness = 0.5.dp,
                                                color = Color.White.copy(alpha = 0.08f),
                                                modifier = Modifier.padding(start = 70.dp),
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            FriendAvatarCircle(req.bestName, req.avatarUrl, size = 44.dp)
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = req.bestName,
                                                    color = Color.White,
                                                    fontSize = 15.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (req.username.isNotBlank()) {
                                                    Text(
                                                        text = "@${req.username}",
                                                        color = PiccioColors.DarkTextSecondary,
                                                        fontSize = 13.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color.White.copy(alpha = 0.08f))
                                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                            ) {
                                                Text(
                                                    text = "Pending",
                                                    color = PiccioColors.DarkTextSecondary,
                                                    fontSize = 12.sp,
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
            }
        }
    }

    confirmRemoveFriend?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmRemoveFriend = null },
            containerColor = PiccioColors.DarkCard,
            title = { Text("Remove ${target.bestName}?", color = Color.White) },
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
                    Text("Remove", color = Color(0xFFFF453A))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoveFriend = null }) {
                    Text("Cancel", color = PiccioColors.IosBlue)
                }
            },
        )
    }
}

@Composable
private fun FriendAvatarCircle(
    name: String,
    avatarUrl: String?,
    size: Dp = 44.dp,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(PiccioColors.GlassAvatarNeutral)
            .border(0.7.dp, Color.White.copy(alpha = 0.12f), CircleShape),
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
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = (size.value * 0.36f).sp,
            )
        }
    }
}
