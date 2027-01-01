package com.piccio.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piccio.app.core.di.AppContainer
import com.piccio.app.data.model.PublicUser
import com.piccio.app.ui.theme.GlassAmbientBackground
import com.piccio.app.ui.theme.PiccioColors

@Composable
fun SafetyNumberScreen(
    container: AppContainer,
    initialPeerUserId: String?,
    onBack: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var localHex by remember { mutableStateOf<String?>(null) }
    var contacts by remember { mutableStateOf<List<PublicUser>>(emptyList()) }
    var selectedPeer by remember { mutableStateOf<PublicUser?>(null) }
    var safetyNumber by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var pickerExpanded by remember { mutableStateOf(false) }
    var copiedNotice by remember { mutableStateOf(false) }
    val changedIds by container.chatEngine.identityChangedUserIds.collectAsState()
    val peerIdentityChanged = selectedPeer != null && selectedPeer!!.id in changedIds

    LaunchedEffect(Unit) {
        loading = true
        runCatching {
            localHex = container.signalEngine.getLocalIdentityFingerprintHex()
            contacts = container.db.getAllContacts()
            selectedPeer = contacts.firstOrNull { it.id == initialPeerUserId } ?: contacts.firstOrNull()
        }
        loading = false
    }

    LaunchedEffect(selectedPeer) {
        val peer = selectedPeer ?: return@LaunchedEffect
        val me = container.vault.currentUser ?: return@LaunchedEffect
        copiedNotice = false
        runCatching { container.chatEngine.ensureSessionsForUser(peer.id, forceFetch = true) }
        safetyNumber = runCatching {
            container.signalEngine.generateSafetyNumber(me.id, peer.id)
        }.getOrNull()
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
                    text = "Safety Number",
                    color = Color(0xFFECEFF4),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            if (loading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        color = PiccioColors.SoftActionIcon,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp),
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1A222B)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = Color(0xFF5EEAD4),
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Text(
                        text = "End-to-End Encryption",
                        color = Color(0xFFECEFF4),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Compare this 60-digit safety number with your contact to verify your encryption.",
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        color = PiccioColors.DarkTextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )

                    Spacer(Modifier.height(2.dp))

                    if (contacts.isNotEmpty()) {
                        // Borderless iOS contact picker row
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF14161B))
                                    .clickable { pickerExpanded = true }
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF222630)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = selectedPeer?.bestName?.firstOrNull()?.uppercase() ?: "?",
                                        color = Color(0xFFECEFF4),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedPeer?.bestName ?: "Select contact",
                                        color = Color(0xFFECEFF4),
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    selectedPeer?.username?.takeIf { it.isNotBlank() }?.let { u ->
                                        Text(
                                            text = "@$u",
                                            color = PiccioColors.DarkTextSecondary,
                                            fontSize = 11.5.sp,
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Switch contact",
                                    tint = PiccioColors.DarkTextSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = pickerExpanded,
                                onDismissRequest = { pickerExpanded = false },
                                shape = RoundedCornerShape(14.dp),
                                containerColor = Color(0xFA181B22),
                                border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.08f)),
                            ) {
                                contacts.forEachIndexed { idx, c ->
                                    if (idx > 0) {
                                        HorizontalDivider(
                                            thickness = 0.5.dp,
                                            color = Color.White.copy(alpha = 0.07f),
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "${c.bestName} (@${c.username})",
                                                color = Color(0xFFECEFF4),
                                                fontSize = 14.sp,
                                            )
                                        },
                                        onClick = {
                                            selectedPeer = c
                                            pickerExpanded = false
                                        },
                                    )
                                }
                            }
                        }

                        // Borderless 60-digit Safety Number Grid Card
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF14161B))
                                .clickable(enabled = safetyNumber != null) {
                                    safetyNumber?.let {
                                        clipboard.setText(AnnotatedString(it))
                                        copiedNotice = true
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = safetyNumber
                                    ?: "Exchange at least one encrypted message with this contact first to generate a safety number.",
                                fontFamily = if (safetyNumber != null) FontFamily.Monospace else FontFamily.Default,
                                fontSize = if (safetyNumber != null) 16.sp else 12.5.sp,
                                lineHeight = if (safetyNumber != null) 26.sp else 18.sp,
                                letterSpacing = if (safetyNumber != null) 0.6.sp else 0.sp,
                                textAlign = TextAlign.Center,
                                color = if (safetyNumber != null) Color(0xFFECEFF4) else PiccioColors.DarkTextSecondary,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (safetyNumber != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = null,
                                        tint = if (copiedNotice) Color(0xFF5EEAD4) else PiccioColors.DarkTextSecondary,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (copiedNotice) "Copied to clipboard" else "Tap to copy",
                                        color = if (copiedNotice) Color(0xFF5EEAD4) else PiccioColors.DarkTextSecondary,
                                        fontSize = 11.5.sp,
                                    )
                                }
                            }
                        }

                        if (peerIdentityChanged) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF231915))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Safety Number Changed",
                                    color = Color(0xFFFFB74D),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                )
                                Text(
                                    text = "${selectedPeer?.bestName ?: "This contact"}'s identity key changed. Verify the 60-digit number above before continuing.",
                                    color = Color(0xFFD6DBE4),
                                    fontSize = 12.5.sp,
                                    lineHeight = 17.sp,
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF1E4F5E))
                                        .clickable {
                                            val p = selectedPeer ?: return@clickable
                                            container.chatEngine.trustNewIdentityKey(p.id)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "Mark as Verified & Trust Key",
                                        color = Color(0xFFECEFF4),
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }

                    if (localHex != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF14161B))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = "YOUR PUBLIC IDENTITY KEY (CURVE25519)",
                                color = PiccioColors.DarkTextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.5.sp,
                            )
                            Text(
                                text = localHex!!,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                color = Color(0xFFB5BCC9),
                            )
                        }
                    }
                }
            }
        }
    }
}
