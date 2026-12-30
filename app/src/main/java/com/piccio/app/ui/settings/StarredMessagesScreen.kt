package com.piccio.app.ui.settings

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piccio.app.core.di.AppContainer
import com.piccio.app.data.model.ChatMessage
import com.piccio.app.ui.theme.GlassAmbientBackground
import com.piccio.app.ui.theme.PiccioColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StarredMessagesScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenChat: (conversationId: String, isGroup: Boolean, peerUserId: String?, groupId: String?, title: String) -> Unit,
) {
    val starred by container.db.observeStarredMessages().collectAsState(initial = emptyList())
    val conversations by container.db.observeConversations().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    Box(modifier = Modifier.fillMaxSize()) {
        GlassAmbientBackground(modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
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
                    text = "Starred Messages",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.width(76.dp))
            }

            if (starred.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.StarOutline,
                        contentDescription = null,
                        tint = PiccioColors.DarkTextSecondary,
                        modifier = Modifier.size(48.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "No starred messages yet",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Long-press any message in a chat and tap Star to bookmark it privately on this device.",
                        color = PiccioColors.DarkTextSecondary,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(starred, key = { it.id }) { msg ->
                        val conv = conversations.firstOrNull { it.conversationId == msg.conversationId }
                        val convTitle = conv?.title ?: if (msg.groupId != null) "Group" else "Chat"
                        StarredMessageCard(
                            msg = msg,
                            convTitle = convTitle,
                            onClick = {
                                val isGrp = !msg.groupId.isNullOrBlank()
                                val peer = if (isGrp) null else (if (msg.isOutgoing) msg.recipientUserId else msg.senderUserId)
                                onOpenChat(msg.conversationId, isGrp, peer, msg.groupId, convTitle)
                            },
                            onUnstar = {
                                scope.launch { container.chatEngine.toggleStarMessage(msg) }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StarredMessageCard(
    msg: ChatMessage,
    convTitle: String,
    onClick: () -> Unit,
    onUnstar: () -> Unit,
) {
    val dateStr = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(msg.createdAtMs))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF14171D))
            .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (msg.isOutgoing) "You → $convTitle" else convTitle,
                    color = PiccioColors.IosBlue,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = dateStr,
                    color = PiccioColors.DarkTextSecondary,
                    fontSize = 11.5.sp,
                )
            }
            Spacer(Modifier.height(5.dp))
            Text(
                text = msg.previewText.ifBlank { "Message" },
                color = Color.White,
                fontSize = 15.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        IconButton(onClick = onUnstar, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = "Remove Star",
                tint = Color(0xFFFFD60A),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
