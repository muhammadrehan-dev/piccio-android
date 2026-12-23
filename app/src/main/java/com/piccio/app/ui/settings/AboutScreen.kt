package com.piccio.app.ui.settings

import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhoneLocked
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piccio.app.R
import com.piccio.app.ui.theme.GlassAmbientBackground
import com.piccio.app.ui.theme.PiccioColors

@Composable
fun AboutScreen(
    onBack: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        GlassAmbientBackground(modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Minimal iOS Navigation Header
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
                    text = "About Piccio",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.width(74.dp))
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // 1. Brand Hero Section
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF14171D))
                        .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
                        .padding(vertical = 24.dp, horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1C212B))
                            .border(0.8.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_piccio_mark),
                            contentDescription = "Piccio",
                            modifier = Modifier.size(46.dp),
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    Text(
                        text = "Piccio",
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Beta 0.9.12.7 • Native Encrypted Messenger",
                        color = PiccioColors.DarkTextSecondary,
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(PiccioColors.IosBlue.copy(alpha = 0.16f))
                            .border(0.6.dp, PiccioColors.IosBlue.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "Created by CH4_Ezio",
                            color = PiccioColors.IosBlue,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                // 2. Who Created This
                AboutSectionHeader("WHO CREATED PICCIO")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF14171D))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(PiccioColors.IosBlue),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "CH4_Ezio",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Creator & Lead Developer",
                                color = PiccioColors.DarkTextSecondary,
                                fontSize = 12.5.sp,
                            )
                        }
                    }
                    Text(
                        text = "Piccio was designed and built by CH4_Ezio to deliver fast, lightweight, zero-knowledge private messaging, group chats, and encrypted voice & video calls without compromising your privacy.",
                        color = Color(0xFFB5BCC9),
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                    )
                }

                // 3. Is Your Data Safe?
                AboutSectionHeader("IS YOUR DATA SAFE?")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF14171D)),
                ) {
                    SafetyFactRow(
                        icon = Icons.Outlined.Lock,
                        iconBg = Color(0xFF0A84FF),
                        title = "True End-to-End Encryption",
                        description = "All 1:1 chats use Signal Protocol (X3DH + Double Ratchet) and group chats use Sender Keys. Messages are encrypted and decrypted strictly on your device — the server never sees your plaintext or private keys.",
                    )
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = Color.White.copy(alpha = 0.07f),
                        modifier = Modifier.padding(start = 58.dp),
                    )
                    SafetyFactRow(
                        icon = Icons.Outlined.PhoneLocked,
                        iconBg = Color(0xFF0A7D8F),
                        title = "Encrypted Voice & Video Calls",
                        description = "1:1 calls run over direct peer-to-peer DTLS-SRTP WebRTC encryption, and group calls use SFrame end-to-end encryption.",
                    )
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = Color.White.copy(alpha = 0.07f),
                        modifier = Modifier.padding(start = 58.dp),
                    )
                    SafetyFactRow(
                        icon = Icons.Outlined.CloudOff,
                        iconBg = Color(0xFF5856D6),
                        title = "Zero-Knowledge Ephemeral Server",
                        description = "Online messages are delivered immediately and never stored on the server. Offline messages and AES-256-GCM encrypted media are automatically deleted from the server 24 hours after delivery.",
                    )
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = Color.White.copy(alpha = 0.07f),
                        modifier = Modifier.padding(start = 58.dp),
                    )
                    SafetyFactRow(
                        icon = Icons.Outlined.Security,
                        iconBg = Color(0xFF1E8E6E),
                        title = "On-Device Encrypted Storage",
                        description = "Your chat history and cryptographic keys stay on your device inside encrypted storage protected by Android Keystore. Logging in on a new device automatically signs out previous sessions.",
                    )
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = Color.White.copy(alpha = 0.07f),
                        modifier = Modifier.padding(start = 58.dp),
                    )
                    SafetyFactRow(
                        icon = Icons.Outlined.VerifiedUser,
                        iconBg = Color(0xFF3A3F4B),
                        title = "Verifiable Safety Numbers",
                        description = "You can compare your 60-digit Safety Number with any contact at any time to verify no third party can intercept your conversation.",
                    )
                }

                // 4. Copyright Footer
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "Copyright © 2026 CH4_Ezio",
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "All rights reserved • Built for privacy",
                        color = PiccioColors.DarkTextSecondary,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun AboutSectionHeader(text: String) {
    Text(
        text = text,
        color = PiccioColors.DarkTextSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.6.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp),
    )
}

@Composable
private fun SafetyFactRow(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    description: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = description,
                color = Color(0xFF9EA6B4),
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )
        }
    }
}
