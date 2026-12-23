package com.piccio.app.ui.chats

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.piccio.app.core.di.AppContainer
import com.piccio.app.data.model.PublicUser
import com.piccio.app.data.repository.SocialRelation
import com.piccio.app.ui.theme.GlassAmbientBackground
import com.piccio.app.ui.theme.PiccioColors
import com.piccio.app.ui.theme.glassSurface
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Minimal iOS Spotlight-style Search Screen with instant local & server user suggestions.
 */
@Composable
fun UserSearchScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onSelectUser: (PublicUser) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var remoteResults by remember { mutableStateOf<List<PublicUser>>(emptyList()) }
    var suggestedRemote by remember { mutableStateOf<List<PublicUser>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val conversations by container.db.observeConversations().collectAsState(initial = emptyList())
    val friendIds by container.socialRepo.friendIds.collectAsState()
    val blockedIds by container.socialRepo.blockedIds.collectAsState()
    val incomingRequests by container.socialRepo.incomingRequests.collectAsState()
    val outgoingRequests by container.socialRepo.outgoingRequests.collectAsState()
    val scope = rememberCoroutineScope()
    var friendBusyId by remember { mutableStateOf<String?>(null) }
    val myId = container.vault.currentUser?.id

    fun relationFor(userId: String): SocialRelation = when {
        userId in blockedIds -> SocialRelation.BLOCKED
        userId in friendIds -> SocialRelation.FRIEND
        incomingRequests.any { it.userId == userId } -> SocialRelation.INCOMING_REQUEST
        outgoingRequests.any { it.userId == userId } -> SocialRelation.OUTGOING_REQUEST
        else -> SocialRelation.NONE
    }

    fun handleFriendAction(user: PublicUser) {
        val rel = relationFor(user.id)
        if (friendBusyId != null) return
        scope.launch {
            friendBusyId = user.id
            when (rel) {
                SocialRelation.NONE -> runCatching { container.socialRepo.sendFriendRequest(user.id) }
                SocialRelation.INCOMING_REQUEST -> {
                    val req = incomingRequests.firstOrNull { it.userId == user.id }
                    if (req != null) runCatching { container.socialRepo.acceptFriendRequest(req.requestId) }
                }
                else -> Unit
            }
            friendBusyId = null
        }
    }

    // Local contacts from existing DMs for instant 0ms suggestions
    val localSuggestions = remember(conversations, myId) {
        conversations
            .filter { !it.isGroup && !it.peerUserId.isNullOrBlank() && it.peerUserId != myId }
            .map { conv ->
                PublicUser(
                    id = conv.peerUserId!!,
                    username = conv.title.lowercase().replace(" ", ""),
                    displayName = conv.title,
                    avatarUrl = conv.avatarUrl,
                )
            }
    }

    // Load initial server suggestions (excluding automated test accounts like alice_<hex> / bob_<hex>)
    LaunchedEffect(Unit) {
        val testUserRegex = Regex("^(alice|bob)_[0-9a-f]{6,}$", RegexOption.IGNORE_CASE)
        val fetched = runCatching {
            val first = container.authRepo.searchUsers("a")
            val second = if (first.size < 8) container.authRepo.searchUsers("e") else emptyList()
            (first + second)
                .distinctBy { it.id }
                .filter { it.id != myId && !testUserRegex.matches(it.username) }
                .take(10)
        }.getOrDefault(emptyList())
        suggestedRemote = fetched
    }

    // Live debounced backend search
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isEmpty()) {
            remoteResults = emptyList()
            error = null
            loading = false
            return@LaunchedEffect
        }
        delay(240L)
        loading = true
        error = null
        runCatching { container.authRepo.searchUsers(q) }
            .onSuccess { list ->
                remoteResults = list.filter { it.id != myId }
                loading = false
            }
            .onFailure {
                error = it.message ?: "Search failed"
                loading = false
            }
    }

    val combinedSuggestions = remember(localSuggestions, suggestedRemote) {
        (localSuggestions + suggestedRemote).distinctBy { it.id }
    }

    val localFiltered = remember(query, localSuggestions) {
        val q = query.trim()
        if (q.isEmpty()) emptyList()
        else localSuggestions.filter {
            it.bestName.contains(q, ignoreCase = true) ||
                it.username.contains(q, ignoreCase = true)
        }
    }

    val searchMatches = remember(localFiltered, remoteResults) {
        (remoteResults + localFiltered).distinctBy { it.id }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        GlassAmbientBackground(modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            // Minimal iOS top search bar + blue secondary 'Cancel'
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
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
                        if (query.isEmpty()) {
                            Text(
                                text = "Search username",
                                color = PiccioColors.DarkTextSecondary,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                            cursorBrush = SolidColor(PiccioColors.IosBlue),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (query.isNotEmpty()) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Clear",
                            tint = PiccioColors.DarkTextSecondary,
                            modifier = Modifier
                                .size(17.dp)
                                .clickable { query = "" },
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Cancel",
                    color = PiccioColors.IosBlue,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Normal,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onBack)
                        .padding(vertical = 6.dp, horizontal = 2.dp),
                )
            }

            if (query.isBlank()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    if (combinedSuggestions.isNotEmpty()) {
                        item(key = "quick_avatars_header") {
                            SectionLabel("SUGGESTED")
                        }
                        item(key = "quick_avatars_row") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                items(combinedSuggestions.take(8), key = { "pill_${it.id}" }) { user ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .width(64.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { onSelectUser(user) }
                                            .padding(vertical = 4.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(52.dp)
                                                .glassSurface(
                                                    shape = CircleShape,
                                                    fillColor = PiccioColors.GlassAvatarNeutral,
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (!user.avatarUrl.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = user.avatarUrl,
                                                    contentDescription = user.bestName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(CircleShape),
                                                )
                                            } else {
                                                Text(
                                                    text = user.bestName.firstOrNull()?.uppercase() ?: "?",
                                                    color = Color.White,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 19.sp,
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = user.bestName.substringBefore(" "),
                                            color = Color.White.copy(alpha = 0.88f),
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "people_list_header") {
                            Spacer(Modifier.height(10.dp))
                            SectionLabel("PEOPLE ON PICCIO")
                        }

                        item(key = "people_grouped_card") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .glassSurface(shape = RoundedCornerShape(16.dp)),
                            ) {
                                combinedSuggestions.forEachIndexed { idx, user ->
                                    MinimalUserRow(
                                        user = user,
                                        relation = relationFor(user.id),
                                        isBusy = friendBusyId == user.id,
                                        onFriendAction = { handleFriendAction(user) },
                                        onClick = { onSelectUser(user) },
                                    )
                                    if (idx < combinedSuggestions.lastIndex) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(start = 68.dp),
                                            thickness = 0.5.dp,
                                            color = Color.White.copy(alpha = 0.08f),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        item(key = "empty_hint") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 80.dp, start = 28.dp, end = 28.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Type a username to find people and start an encrypted chat.",
                                    color = PiccioColors.DarkTextSecondary,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    when {
                        loading && searchMatches.isEmpty() -> CircularProgressIndicator(
                            color = PiccioColors.IosBlue,
                            strokeWidth = 2.dp,
                            modifier = Modifier
                                .size(26.dp)
                                .align(Alignment.TopCenter)
                                .padding(top = 32.dp),
                        )

                        error != null && searchMatches.isEmpty() -> Text(
                            text = error!!,
                            color = PiccioColors.Danger,
                            fontSize = 14.sp,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 36.dp, start = 24.dp, end = 24.dp),
                        )

                        searchMatches.isEmpty() -> Text(
                            text = "No results for \"$query\"",
                            color = PiccioColors.DarkTextSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 42.dp),
                        )

                        else -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        ) {
                            item(key = "results_header") {
                                Text(
                                    text = "RESULTS",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PiccioColors.DarkTextSecondary,
                                    letterSpacing = 0.6.sp,
                                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                                )
                            }
                            item(key = "results_card") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .glassSurface(shape = RoundedCornerShape(16.dp)),
                                ) {
                                    searchMatches.forEachIndexed { idx, user ->
                                        MinimalUserRow(
                                            user = user,
                                            relation = relationFor(user.id),
                                            isBusy = friendBusyId == user.id,
                                            onFriendAction = { handleFriendAction(user) },
                                            onClick = { onSelectUser(user) },
                                        )
                                        if (idx < searchMatches.lastIndex) {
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
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        color = PiccioColors.DarkTextSecondary,
        letterSpacing = 0.6.sp,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
    )
}

@Composable
private fun MinimalUserRow(
    user: PublicUser,
    relation: SocialRelation = SocialRelation.NONE,
    isBusy: Boolean = false,
    onFriendAction: () -> Unit = {},
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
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
            if (!user.avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = user.avatarUrl,
                    contentDescription = user.bestName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
                )
            } else {
                Text(
                    text = user.bestName.firstOrNull()?.uppercase() ?: "?",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = user.bestName,
                fontWeight = FontWeight.Medium,
                fontSize = 15.5.sp,
                color = Color.White,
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
        when (relation) {
            SocialRelation.FRIEND -> Text(
                text = "Friends",
                color = Color(0xFF30D158),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(end = 6.dp),
            )
            SocialRelation.OUTGOING_REQUEST -> Text(
                text = "Pending",
                color = PiccioColors.DarkTextSecondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(end = 6.dp),
            )
            SocialRelation.BLOCKED -> Text(
                text = "Blocked",
                color = PiccioColors.Danger,
                fontSize = 12.sp,
                modifier = Modifier.padding(end = 6.dp),
            )
            SocialRelation.INCOMING_REQUEST -> Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(PiccioColors.IosBlue)
                    .clickable(enabled = !isBusy, onClick = onFriendAction)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = if (isBusy) "..." else "Accept",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            SocialRelation.NONE -> Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(PiccioColors.IosBlue.copy(alpha = 0.16f))
                    .clickable(enabled = !isBusy, onClick = onFriendAction)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = if (isBusy) "..." else "Add",
                    color = PiccioColors.IosBlue,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = PiccioColors.DarkTextSecondary.copy(alpha = 0.6f),
            modifier = Modifier.size(18.dp),
        )
    }
}
