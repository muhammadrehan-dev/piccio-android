package com.piccio.app.ui.chats

import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.emoji2.emojipicker.EmojiPickerView
import coil.compose.AsyncImage
import com.piccio.app.core.di.AppContainer
import com.piccio.app.data.model.ChatMessage
import com.piccio.app.data.model.ConversationSummary
import com.piccio.app.data.model.GroupMessageInfo
import com.piccio.app.data.model.GroupMessageReceiptMember
import com.piccio.app.data.model.MessageKind
import com.piccio.app.data.model.MessageStatus
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale

private val QUICK_REACTIONS = listOf("❤️", "😂", "😮", "😢", "🙏", "👍")
private val ActionIosBlue = Color(0xFF0A84FF)
private val ActionDanger = Color(0xFFFF453A)
private val ActionSheetBg = Color(0xF514171D)
private val ActionCardBg = Color(0xFF1C2028)
private val ActionMuted = Color(0xFF8E95A3)

private data class EmojiCategory(
    val icon: String,
    val label: String,
    val emojis: List<String>,
)

private val EMOJI_CATEGORIES = listOf(
    EmojiCategory(
        icon = "😀",
        label = "Smileys",
        emojis = listOf(
            "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂",
            "🙂", "🙃", "🫠", "😉", "😊", "😇", "🥰", "😍",
            "🤩", "😘", "😗", "☺️", "😚", "😙", "🥲", "😋",
            "😛", "😜", "🤪", "😝", "🤑", "🤗", "🤭", "🫢",
            "🫣", "🤫", "🤔", "🫡", "🤐", "🤨", "😐", "😑",
            "😶", "🫥", "😏", "😒", "🙄", "😬", "🤥", "😌",
            "😔", "😪", "🤤", "😴", "😷", "🤒", "🤕", "🤢",
            "🤮", "🤧", "🥵", "🥶", "🥴", "😵", "😵‍💫", "🤯",
            "🤠", "🥳", "🥸", "😎", "🤓", "🧐", "😕", "🫤",
            "😟", "🙁", "☹️", "😮", "😯", "😲", "😳", "🥺",
            "🥹", "😦", "😧", "😨", "😰", "😥", "😢", "😭",
            "😱", "😖", "😣", "😞", "😓", "😩", "😫", "🥱",
            "😤", "😡", "😠", "🤬", "😈", "👿", "💀", "☠️",
            "💩", "🤡", "👹", "👺", "👻", "👽", "👾", "🤖",
        ),
    ),
    EmojiCategory(
        icon = "👍",
        label = "Hands",
        emojis = listOf(
            "👍", "👎", "👏", "🙌", "🫶", "👐", "🤲", "🤝",
            "🙏", "✍️", "💅", "🤳", "💪", "🦾", "🦵", "🦶",
            "👋", "🤚", "🖐️", "✋", "🖖", "🫱", "🫲", "🫳",
            "🫴", "👌", "🤌", "🤏", "✌️", "🤞", "🫰", "🤟",
            "🤘", "🤙", "👈", "👉", "👆", "🖕", "👇", "☝️",
            "🫵", "✊", "👊", "🤛", "🤜", "👀", "👁️", "👅",
            "👄", "💋", "🧠", "🫀", "🫁", "🫂", "👤", "👥",
        ),
    ),
    EmojiCategory(
        icon = "❤️",
        label = "Hearts",
        emojis = listOf(
            "❤️", "🩷", "🧡", "💛", "💚", "💙", "🩵", "💜",
            "🤎", "🖤", "🩶", "🤍", "💔", "❤️‍🔥", "❤️‍🩹", "❣️",
            "💕", "💞", "💓", "💗", "💖", "💘", "💝", "💟",
            "💯", "💢", "💥", "💫", "💦", "💨", "🕳️", "💬",
            "💭", "💤", "✨", "⭐", "🌟", "🔥", "⚡", "🎉",
            "🎊", "🎈", "🎁", "🏆", "🥇", "🥈", "🥉", "👑",
            "💎", "🌹", "🥀", "🌺", "🌸", "🌼", "🌻", "🍀",
        ),
    ),
    EmojiCategory(
        icon = "🐶",
        label = "Animals",
        emojis = listOf(
            "🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼",
            "🐻‍❄️", "🐨", "🐯", "🦁", "🐮", "🐷", "🐸", "🐵",
            "🙈", "🙉", "🙊", "🐒", "🐔", "🐧", "🐦", "🐤",
            "🦆", "🦅", "🦉", "🦇", "🐺", "🐗", "🐴", "🦄",
            "🐝", "🐛", "🦋", "🐌", "🐞", "🐜", "🐢", "🐍",
            "🦎", "🦖", "🐙", "🦑", "🦐", "🦀", "🐡", "🐠",
            "🐟", "🐬", "🐳", "🦈", "🐊", "🐆", "🦓", "🦍",
        ),
    ),
    EmojiCategory(
        icon = "🍔",
        label = "Food",
        emojis = listOf(
            "🍏", "🍎", "🍐", "🍊", "🍋", "🍌", "🍉", "🍇",
            "🍓", "🫐", "🍈", "🍒", "🍑", "🥭", "🍍", "🥥",
            "🥝", "🍅", "🥑", "🥦", "🌽", "🌶️", "🥔", "🍞",
            "🥐", "🥖", "🧀", "🥚", "🍳", "🥞", "🥓", "🥩",
            "🍗", "🍖", "🌭", "🍔", "🍟", "🍕", "🌮", "🌯",
            "🥪", "🍜", "🍝", "🍣", "🍤", "🍦", "🍩", "🍪",
            "🎂", "🍰", "🧁", "🍫", "🍬", "🍭", "☕", "🍵",
            "🧋", "🥤", "🧃", "🍺", "🥂", "🍷", "🍹", "🍾",
        ),
    ),
    EmojiCategory(
        icon = "⚽",
        label = "Activity",
        emojis = listOf(
            "⚽", "🏀", "🏈", "⚾", "🎾", "🏐", "🏉", "🎱",
            "🏓", "🏸", "🏒", "🏏", "⛳", "🏹", "🥊", "🥋",
            "🛹", "🛼", "🚴", "🏊", "🎮", "🕹️", "🎲", "♟️",
            "♠️", "♥️", "♦️", "♣️", "🃏", "🎯", "🎳", "🎧",
            "🎤", "🎸", "🎹", "🥁", "🎺", "🎻", "🎬", "🎨",
            "🚗", "🚕", "🏎️", "🚓", "🚑", "🚒", "✈️", "🚀",
            "🛸", "🚁", "⛵", "🚢", "🏠", "🏖️", "🏔️", "🌙",
        ),
    ),
    EmojiCategory(
        icon = "💡",
        label = "Symbols",
        emojis = listOf(
            "💡", "🔦", "📱", "💻", "⌨️", "🖥️", "📷", "🎥",
            "📞", "☎️", "📺", "⏰", "⏳", "💰", "💵", "💳",
            "📈", "📉", "📌", "📎", "🔒", "🔓", "🔑", "🛡️",
            "✅", "❌", "⭕", "❗", "❓", "⚠️", "🚫", "♻️",
            "➕", "➖", "✖️", "➗", "➡️", "⬅️", "⬆️", "⬇️",
            "🔄", "🎵", "🎶", "🔔", "🔕", "📣", "📍", "🏁",
            "🚩", "🏳️", "🏴", "☀️", "⛅", "🌧️", "❄️", "🌈",
        ),
    ),
)

/**
 * Smooth, 60 FPS native Jetpack Compose Emoji Picker.
 * Replaces AndroidView EmojiPickerView so vertical scrolling NEVER locks inside
 * ModalBottomSheet, Dialog, or the chat composer on Android 9 through 16.
 */
@Composable
fun PiccioEmojiPickerView(
    onEmojiSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedCategoryIdx by remember { mutableStateOf(0) }
    val gridState = rememberLazyGridState()
    val currentCategory = EMOJI_CATEGORIES[selectedCategoryIdx]

    LaunchedEffect(selectedCategoryIdx) {
        gridState.scrollToItem(0)
    }

    Column(
        modifier = modifier
            .background(Color(0xFF0E1014))
            .padding(top = 4.dp),
    ) {
        // Horizontal Category Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EMOJI_CATEGORIES.forEachIndexed { idx, cat ->
                val active = idx == selectedCategoryIdx
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { selectedCategoryIdx = idx }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = cat.icon, fontSize = 18.sp)
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.08f))

        // Scrollable 8-column Emoji Grid (pure Compose LazyVerticalGrid)
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(8),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
        ) {
            items(currentCategory.emojis) { emoji ->
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onEmojiSelected(emoji) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = emoji, fontSize = 24.sp)
                }
            }
        }
    }
}

/**
 * Minimal iOS / WhatsApp dark-mode reaction pill nestled cleanly against the bottom edge of the bubble.
 * No loud blue border — uses a sleek smoked charcoal capsule with a subtle dark cutout ring.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessageReactionChipsRow(
    reactions: Map<String, List<String>>,
    currentUserId: String?,
    isOutgoing: Boolean,
    onOpenReactionsSheet: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val entries = remember(reactions) {
        reactions.entries.filter { it.value.isNotEmpty() }
    }
    if (entries.isEmpty()) return

    val totalCount = remember(entries) { entries.sumOf { it.value.size } }
    val primaryEmoji = entries.first().key

    Box(
        modifier = modifier.offset(y = (-7).dp),
        contentAlignment = if (isOutgoing) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color(0xFF1F242B))
                .border(
                    width = 1.6.dp,
                    color = Color(0xFF0A0D10),
                    shape = RoundedCornerShape(50),
                )
                .clickable { onOpenReactionsSheet(primaryEmoji) }
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            entries.take(4).forEach { (emoji, _) ->
                Text(
                    text = emoji,
                    fontSize = 13.sp,
                    lineHeight = 15.sp,
                )
            }
            if (totalCount > 1) {
                Text(
                    text = totalCount.toString(),
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 13.sp,
                    modifier = Modifier.padding(start = 1.dp),
                )
            }
        }
    }
}

data class ReactorProfile(
    val userId: String,
    val displayName: String,
    val username: String? = null,
    val avatarUrl: String? = null,
)

/**
 * WhatsApp-style "Who reacted" bottom sheet with emoji filter tabs and tap-to-remove for your own reaction.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageReactionsDetailSheet(
    message: ChatMessage,
    initialFilterEmoji: String?,
    currentUserId: String?,
    resolveProfile: (String) -> ReactorProfile,
    onRemoveOwnReaction: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val nonEmpty = remember(message.reactions) {
        message.reactions.entries.filter { it.value.isNotEmpty() }
    }
    var selectedFilter by remember(message.id, initialFilterEmoji) {
        mutableStateOf<String?>(null) // Default to "All" so user immediately sees everyone; tabs let them filter
    }
    val totalCount = remember(nonEmpty) { nonEmpty.sumOf { it.value.size } }

    LaunchedEffect(totalCount) {
        if (totalCount == 0) onDismiss()
    }

    val flatItems = remember(nonEmpty, selectedFilter, currentUserId) {
        val list = buildList {
            for ((emoji, userIds) in nonEmpty) {
                if (selectedFilter != null && selectedFilter != emoji) continue
                for (uid in userIds) {
                    add(uid to emoji)
                }
            }
        }
        // Show current user's own reaction(s) first so tap-to-remove is effortless
        list.sortedBy { (uid, _) -> if (uid == currentUserId) 0 else 1 }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
        ) {
            // Minimal single-row filter strip (replaces bulky header + big bordered pills)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReactionFilterTab(
                    label = "All $totalCount",
                    selected = selectedFilter == null,
                    onClick = { selectedFilter = null },
                )
                for ((emoji, users) in nonEmpty) {
                    ReactionFilterTab(
                        label = "$emoji ${users.size}",
                        selected = selectedFilter == emoji,
                        onClick = { selectedFilter = emoji },
                    )
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.07f))

            // Frameless compact iOS reactors list
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp),
            ) {
                items(
                    items = flatItems,
                    key = { (uid, emoji) -> "$uid::$emoji" },
                ) { (uid, emoji) ->
                    val isMe = uid == currentUserId
                    val profile = remember(uid) { resolveProfile(uid) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = isMe) {
                                onRemoveOwnReaction(emoji)
                            }
                            .padding(horizontal = 4.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF262A33)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!profile.avatarUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = profile.avatarUrl,
                                    contentDescription = profile.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(
                                    text = profile.displayName.firstOrNull()?.uppercase() ?: "?",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isMe) "You" else profile.displayName,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val sub = if (isMe) {
                                "Tap to remove"
                            } else {
                                profile.username?.takeIf { it.isNotBlank() }?.let { "@$it" }.orEmpty()
                            }
                            if (sub.isNotEmpty()) {
                                Text(
                                    text = sub,
                                    color = ActionMuted,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = emoji,
                            fontSize = 18.sp,
                        )
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = Color.White.copy(alpha = 0.05f),
                        modifier = Modifier.padding(start = 46.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ReactionFilterTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else ActionMuted,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

/**
 * Sleek dark iOS-style message long-press sheet:
 * - Quick reaction bar + expandable full Emoji2 picker
 * - Copy text
 * - Edit (own non-deleted text messages)
 * - Delete for Everyone (own non-deleted messages)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageActionsSheet(
    message: ChatMessage,
    currentUserId: String?,
    showMessageInfo: Boolean = false,
    canPin: Boolean = true,
    isPinned: Boolean = message.isPinned,
    onDismiss: () -> Unit,
    onReact: (String) -> Unit,
    onReply: () -> Unit,
    onForward: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleStar: () -> Unit,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onDeleteForMe: () -> Unit = {},
    onRequestDelete: () -> Unit,
    onOpenMessageInfo: (() -> Unit)? = null,
) {
    var showFullEmojiPicker by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val canEdit = message.isOutgoing && !message.isDeleted && message.kind == MessageKind.TEXT
    val canDelete = message.isOutgoing && !message.isDeleted
    val canCopy = !message.isDeleted && message.text.isNotBlank()
    val canInfo = showMessageInfo && message.isOutgoing && !message.isDeleted && onOpenMessageInfo != null

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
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
                .padding(bottom = 14.dp),
        ) {
            if (showFullEmojiPicker) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "React with emoji",
                        color = Color(0xFFECEFF4),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    IconButton(
                        onClick = { showFullEmojiPicker = false },
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close picker",
                            tint = ActionMuted,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                PiccioEmojiPickerView(
                    onEmojiSelected = { emoji ->
                        onReact(emoji)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )
            } else {
                if (!message.isDeleted) {
                    // Slim borderless iOS quick reaction pill
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF1A1D24))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (emoji in QUICK_REACTIONS) {
                            val selected = currentUserId != null && message.reactions[emoji]?.contains(currentUserId) == true
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent,
                                    )
                                    .clickable {
                                        onReact(emoji)
                                        onDismiss()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(text = emoji, fontSize = 20.sp)
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.09f))
                                .clickable { showFullEmojiPicker = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "More Emojis",
                                tint = Color(0xFFD6DBE4),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                }

                // Minimal single-line message snippet
                if (message.text.isNotBlank()) {
                    Text(
                        text = message.text,
                        color = ActionMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                }

                // Minimal borderless iOS context menu
                if (!message.isDeleted) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF1A1D24)),
                    ) {
                        MessageActionRow(
                            icon = Icons.AutoMirrored.Rounded.Reply,
                            label = "Reply",
                            tint = Color(0xFFECEFF4),
                            onClick = {
                                onDismiss()
                                onReply()
                            },
                        )

                        HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.06f))
                        MessageActionRow(
                            icon = Icons.AutoMirrored.Rounded.Forward,
                            label = "Forward",
                            tint = Color(0xFFECEFF4),
                            onClick = {
                                onDismiss()
                                onForward()
                            },
                        )

                        if (canPin) {
                            HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.06f))
                            MessageActionRow(
                                icon = Icons.Rounded.PushPin,
                                label = if (isPinned) "Unpin" else "Pin",
                                tint = Color(0xFFECEFF4),
                                onClick = {
                                    onDismiss()
                                    onTogglePin()
                                },
                            )
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.06f))
                        MessageActionRow(
                            icon = if (message.isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            label = if (message.isStarred) "Unstar" else "Star",
                            tint = if (message.isStarred) Color(0xFFFFD60A) else Color(0xFFECEFF4),
                            onClick = {
                                onDismiss()
                                onToggleStar()
                            },
                        )

                        if (canInfo) {
                            HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.06f))
                            MessageActionRow(
                                icon = Icons.Outlined.Info,
                                label = "Info",
                                tint = Color(0xFFECEFF4),
                                onClick = {
                                    onDismiss()
                                    onOpenMessageInfo?.invoke()
                                },
                            )
                        }
                        if (canCopy) {
                            HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.06f))
                            MessageActionRow(
                                icon = Icons.Rounded.ContentCopy,
                                label = "Copy",
                                tint = Color(0xFFECEFF4),
                                onClick = {
                                    onCopy()
                                    onDismiss()
                                },
                            )
                        }
                        if (canEdit) {
                            HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.06f))
                            MessageActionRow(
                                icon = Icons.Rounded.Edit,
                                label = "Edit",
                                tint = Color(0xFFECEFF4),
                                onClick = {
                                    onEdit()
                                    onDismiss()
                                },
                            )
                        }
                        if (canDelete) {
                            HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.06f))
                            MessageActionRow(
                                icon = Icons.Rounded.DeleteOutline,
                                label = "Delete for Everyone",
                                tint = ActionDanger,
                                onClick = {
                                    onDismiss()
                                    onRequestDelete()
                                },
                            )
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.06f))
                        MessageActionRow(
                            icon = Icons.Rounded.DeleteOutline,
                            label = "Delete for Me",
                            tint = ActionDanger.copy(alpha = 0.9f),
                            onClick = {
                                onDismiss()
                                onDeleteForMe()
                            },
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF1A1D24)),
                    ) {
                        MessageActionRow(
                            icon = Icons.Rounded.DeleteOutline,
                            label = "Delete for Me",
                            tint = ActionDanger,
                            onClick = {
                                onDismiss()
                                onDeleteForMe()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageActionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
fun DeleteMessageConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF161A22),
        titleContentColor = Color.White,
        textContentColor = ActionMuted,
        title = {
            Text(
                text = "Delete for everyone?",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Text(
                text = "This message will be permanently removed for everyone in this chat.",
                fontSize = 14.sp,
                lineHeight = 19.sp,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = "Delete",
                    color = ActionDanger,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Cancel",
                    color = ActionIosBlue,
                )
            }
        },
    )
}

/**
 * Native iOS WhatsApp-style full-screen Message Info view that slides smoothly from the right
 * inside the existing window (zero ModalBottomSheet / Dialog creation lag), with interactive
 * swipe-right-to-dismiss.
 */
@Composable
fun MessageInfoSidePanel(
    container: AppContainer,
    isGroup: Boolean,
    groupId: String?,
    message: ChatMessage?,
    onDismiss: () -> Unit,
) {
    // Keep last shown message during slide-out so exit animation stays populated
    var cachedMessage by remember { mutableStateOf<ChatMessage?>(null) }
    if (message != null) {
        cachedMessage = message
    }
    val visible = message != null

    BackHandler(enabled = visible) {
        onDismiss()
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            initialOffsetX = { fullWidth -> fullWidth },
        ),
        exit = slideOutHorizontally(
            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
            targetOffsetX = { fullWidth -> fullWidth },
        ),
        modifier = Modifier.fillMaxSize(),
    ) {
        val activeMsg = cachedMessage ?: return@AnimatedVisibility
        val scope = rememberCoroutineScope()
        val density = LocalDensity.current
        val dismissThresholdPx = remember(density) { with(density) { 88.dp.toPx() } }
        val dragOffsetX = remember(activeMsg.id) { Animatable(0f) }

        LaunchedEffect(activeMsg.id, visible) {
            if (visible) dragOffsetX.snapTo(0f)
        }

        var groupInfo by remember(activeMsg.id) { mutableStateOf<GroupMessageInfo?>(null) }
        var loading by remember(activeMsg.id) { mutableStateOf(isGroup && groupId != null) }
        var errorMsg by remember(activeMsg.id) { mutableStateOf<String?>(null) }

        LaunchedEffect(isGroup, groupId, activeMsg.id) {
            if (!isGroup || groupId == null) {
                loading = false
                return@LaunchedEffect
            }
            loading = true
            errorMsg = null
            runCatching { container.groupRepo.fetchGroupMessageInfo(groupId, activeMsg.id) }
                .onSuccess {
                    groupInfo = it
                    loading = false
                }
                .onFailure { err ->
                    val raw = err.message.orEmpty()
                    errorMsg = if (raw.contains("404") || raw.contains("not found", ignoreCase = true)) {
                        "Receipt details are only retained for 24 hours."
                    } else {
                        raw.ifBlank { "Could not load message info." }
                    }
                    loading = false
                }
        }

        val isRead = activeMsg.status == MessageStatus.READ
        val isDelivered = activeMsg.status == MessageStatus.DELIVERED || isRead
        val isSent = activeMsg.status.rank >= MessageStatus.SENT.rank

        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = dragOffsetX.value }
                .background(Color(0xFF0A0C10))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {},
                )
                .pointerInput(activeMsg.id) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, dragAmount ->
                            val next = (dragOffsetX.value + dragAmount).coerceAtLeast(0f)
                            if (next > 0f || dragOffsetX.value > 0f) {
                                change.consume()
                                scope.launch { dragOffsetX.snapTo(next) }
                            }
                        },
                        onDragEnd = {
                            if (dragOffsetX.value >= dismissThresholdPx) {
                                onDismiss()
                            } else {
                                scope.launch {
                                    dragOffsetX.animateTo(
                                        0f,
                                        spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium),
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                dragOffsetX.animateTo(
                                    0f,
                                    spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium),
                                )
                            }
                        },
                    )
                },
        ) {
            // Minimal iOS Top Navigation Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0E1117)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(50.dp)
                        .padding(horizontal = 6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Back",
                            tint = Color(0xFFECEFF4),
                            modifier = Modifier.size(26.dp),
                        )
                        Text(
                            text = "Back",
                            color = Color(0xFFECEFF4),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Normal,
                        )
                    }
                    Text(
                        text = "Message Info",
                        color = Color(0xFFECEFF4),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = Color.White.copy(alpha = 0.07f),
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
            ) {
                // Lightweight WhatsApp-style preview band
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0E1218))
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 280.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF153844))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.End,
                    ) {
                        Text(
                            text = activeMsg.previewText.ifBlank { "Message" },
                            color = Color(0xFFECEFF4),
                            fontSize = 14.5.sp,
                            lineHeight = 19.sp,
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(3.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = formatReceiptTimestamp(activeMsg.createdAtMs),
                                color = Color(0x94DCE8EE),
                                fontSize = 10.5.sp,
                            )
                            val tickIcon = if (isDelivered) Icons.Rounded.DoneAll else Icons.Rounded.Done
                            val tickTint = if (isRead) Color(0xFF5EEAD4) else Color(0x94DCE8EE)
                            Icon(
                                imageVector = tickIcon,
                                contentDescription = null,
                                tint = tickTint,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = Color.White.copy(alpha = 0.06f),
                )

                Spacer(Modifier.height(16.dp))

                // Receipts Card
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    if (isGroup && groupId != null) {
                        when {
                            loading -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF14161B))
                                        .height(96.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(
                                        color = Color(0xFFD6DBE4),
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }

                            errorMsg != null -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF14161B))
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = errorMsg!!,
                                        color = ActionMuted,
                                        fontSize = 13.sp,
                                    )
                                }
                            }

                            groupInfo != null -> {
                                val data = groupInfo!!
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF14161B)),
                                ) {
                                    MinimalReceiptSection(
                                        title = "Read by",
                                        count = data.readBy.size,
                                        icon = Icons.Rounded.DoneAll,
                                        iconTint = Color(0xFF5EEAD4),
                                        emptyLabel = "None yet",
                                        members = data.readBy,
                                        timestampSelector = { m -> formatIsoReceiptTime(m.readAt) },
                                    )
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = Color.White.copy(alpha = 0.07f),
                                    )
                                    MinimalReceiptSection(
                                        title = "Delivered to",
                                        count = data.deliveredTo.size,
                                        icon = Icons.Rounded.DoneAll,
                                        iconTint = ActionMuted,
                                        emptyLabel = if (data.readBy.isNotEmpty() && data.pending.isEmpty()) "All read" else "None yet",
                                        members = data.deliveredTo,
                                        timestampSelector = { m -> formatIsoReceiptTime(m.deliveredAt) },
                                    )
                                    if (data.pending.isNotEmpty()) {
                                        HorizontalDivider(
                                            thickness = 0.5.dp,
                                            color = Color.White.copy(alpha = 0.07f),
                                        )
                                        MinimalReceiptSection(
                                            title = "Pending",
                                            count = data.pending.size,
                                            icon = Icons.Rounded.AccessTime,
                                            iconTint = ActionMuted,
                                            emptyLabel = "",
                                            members = data.pending,
                                            timestampSelector = { "Pending" },
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF14161B)),
                        ) {
                            DmReceiptStatusRow(
                                icon = Icons.Rounded.DoneAll,
                                iconTint = if (isRead) Color(0xFF5EEAD4) else ActionMuted.copy(alpha = 0.45f),
                                label = "Read",
                                value = if (isRead) {
                                    activeMsg.readAtMs?.let { formatReceiptTimestamp(it) } ?: "Read"
                                } else {
                                    "Not read yet"
                                },
                            )
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = Color.White.copy(alpha = 0.06f),
                                modifier = Modifier.padding(start = 42.dp),
                            )
                            DmReceiptStatusRow(
                                icon = Icons.Rounded.DoneAll,
                                iconTint = if (isDelivered) Color(0xFFD6DBE4) else ActionMuted.copy(alpha = 0.45f),
                                label = "Delivered",
                                value = if (isDelivered) {
                                    activeMsg.deliveredAtMs?.let { formatReceiptTimestamp(it) } ?: "Delivered"
                                } else {
                                    "Not delivered yet"
                                },
                            )
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = Color.White.copy(alpha = 0.06f),
                                modifier = Modifier.padding(start = 42.dp),
                            )
                            DmReceiptStatusRow(
                                icon = Icons.Rounded.Done,
                                iconTint = if (isSent) Color(0xFFD6DBE4) else ActionMuted,
                                label = "Sent",
                                value = if (isSent) formatReceiptTimestamp(activeMsg.createdAtMs) else "Pending",
                            )
                            if (activeMsg.isEdited && activeMsg.editedAtMs != null) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = Color.White.copy(alpha = 0.06f),
                                    modifier = Modifier.padding(start = 42.dp),
                                )
                                DmReceiptStatusRow(
                                    icon = Icons.Rounded.Edit,
                                    iconTint = ActionMuted,
                                    label = "Edited",
                                    value = formatReceiptTimestamp(activeMsg.editedAtMs),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DmReceiptStatusRow(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            color = Color(0xFFECEFF4),
            fontSize = 14.sp,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            color = ActionMuted,
            fontSize = 12.5.sp,
        )
    }
}

@Composable
private fun MinimalReceiptSection(
    title: String,
    count: Int,
    icon: ImageVector,
    iconTint: Color,
    emptyLabel: String,
    members: List<GroupMessageReceiptMember>,
    timestampSelector: (GroupMessageReceiptMember) -> String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                color = Color(0xFFECEFF4),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (members.isEmpty() && emptyLabel.isNotEmpty()) emptyLabel else count.toString(),
                color = ActionMuted,
                fontSize = 12.sp,
            )
        }

        if (members.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            members.forEachIndexed { idx, member ->
                if (idx > 0) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = Color.White.copy(alpha = 0.05f),
                        modifier = Modifier.padding(start = 54.dp),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF262A34)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!member.avatarUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = member.avatarUrl,
                                contentDescription = member.bestName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                text = member.bestName.firstOrNull()?.uppercase() ?: "?",
                                color = Color(0xFFECEFF4),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = member.bestName,
                            color = Color(0xFFECEFF4),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (member.username.isNotBlank()) {
                            Text(
                                text = "@${member.username}",
                                color = ActionMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = timestampSelector(member),
                        color = ActionMuted,
                        fontSize = 11.5.sp,
                    )
                }
            }
        }
    }
}

private fun formatIsoReceiptTime(iso: String?): String {
    if (iso.isNullOrBlank()) return ""
    val ms = runCatching { Instant.parse(iso).toEpochMilli() }.getOrNull() ?: return ""
    return formatReceiptTimestamp(ms)
}

private fun formatReceiptTimestamp(epochMs: Long): String {
    val now = Date()
    val target = Date(epochMs)
    val sameDay = SimpleDateFormat("yyyyMMdd", Locale.US).format(now) ==
        SimpleDateFormat("yyyyMMdd", Locale.US).format(target)
    val pattern = if (sameDay) "h:mm a" else "MMM d, h:mm a"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(target)
}

/**
 * Forward-to-Chat bottom sheet listing all conversations (DMs & Groups) with live search.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForwardMessageSheet(
    conversations: List<ConversationSummary>,
    onSelectConversation: (ConversationSummary) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(conversations, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) conversations
        else conversations.filter { it.title.lowercase().contains(q) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Forward to...",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = ActionMuted)
                }
            }

            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search chats & groups", color = ActionMuted) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = ActionMuted) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = ActionIosBlue,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(ActionCardBg)
                    .border(0.7.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp)),
            ) {
                items(filtered, key = { it.conversationId }) { conv ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectConversation(conv) }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF282E3A)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!conv.avatarUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = conv.avatarUrl,
                                    contentDescription = conv.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else if (conv.isGroup) {
                                Icon(Icons.Rounded.Groups, contentDescription = null, tint = ActionIosBlue, modifier = Modifier.size(20.dp))
                            } else {
                                Text(
                                    text = conv.title.firstOrNull()?.uppercase() ?: "?",
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = conv.title,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (conv.isGroup) "Group" else "Direct chat",
                                color = ActionMuted,
                                fontSize = 12.sp,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Forward,
                            contentDescription = "Forward",
                            tint = ActionIosBlue,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = Color.White.copy(alpha = 0.06f),
                        modifier = Modifier.padding(start = 64.dp),
                    )
                }
            }
        }
    }
}
