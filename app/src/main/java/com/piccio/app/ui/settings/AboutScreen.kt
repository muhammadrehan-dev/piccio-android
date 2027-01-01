package com.piccio.app.ui.settings

import androidx.compose.foundation.Image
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
                    text = "About Piccio",
                    color = Color(0xFFECEFF4),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // 1. Compact Minimal Brand Hero
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF14161B))
                        .padding(vertical = 20.dp, horizontal = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1E222B)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_piccio_mark),
                            contentDescription = "Piccio",
                            modifier = Modifier.size(36.dp),
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    Text(
                        text = "Piccio",
                        color = Color(0xFFECEFF4),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Beta 0.9.13.1 • Native Encrypted Messenger",
                        color = PiccioColors.DarkTextSecondary,
                        fontSize = 12.5.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "Created by CH4_Ezio",
                            color = Color(0xFFECEFF4),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                // 2. Who Created This
                AboutSectionHeader("WHO CREATED PICCIO")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF14161B))
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Code,
                            contentDescription = null,
                            tint = PiccioColors.SoftActionIcon,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "CH4_Ezio",
                                color = Color(0xFFECEFF4),
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Creator & Lead Developer",
                                color = PiccioColors.DarkTextSecondary,
                                fontSize = 11.5.sp,
                            )
                        }
                    }
                    Text(
                        text = "Piccio was designed and built by CH4_Ezio to deliver fast, lightweight, zero-knowledge private messaging, group chats, and encrypted voice & video calls without compromising your privacy.",
                        color = Color(0xFFA6AEBC),
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                    )
                }

                // 3. Is Your Data Safe?
                AboutSectionHeader("IS YOUR DATA SAFE?")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF14161B)),
                ) {
                    SafetyFactRow(
                        icon = Icons.Outlined.Lock,
                        title = "True End-to-End Encryption",
                        description = "All 1:1 chats use Signal Protocol (X3DH + Double Ratchet) and group chats use Sender Keys. Messages are encrypted strictly on your device — the server never sees your plaintext or private keys.",
                    )
                    AboutHairline()
                    SafetyFactRow(
                        icon = Icons.Outlined.PhoneLocked,
                        title = "Encrypted Voice & Video Calls",
                        description = "1:1 calls run over direct peer-to-peer DTLS-SRTP WebRTC encryption, and group calls use SFrame end-to-end encryption.",
                    )
                    AboutHairline()
                    SafetyFactRow(
                        icon = Icons.Outlined.CloudOff,
                        title = "Zero-Knowledge Ephemeral Server",
                        description = "Online messages are delivered immediately and never stored on the server. Offline messages and AES-256-GCM encrypted media are automatically purged 24 hours after delivery.",
                    )
                    AboutHairline()
                    SafetyFactRow(
                        icon = Icons.Outlined.Security,
                        title = "On-Device Encrypted Storage",
                        description = "Your chat history and cryptographic keys stay on your device inside encrypted storage protected by Android Keystore.",
                    )
                    AboutHairline()
                    SafetyFactRow(
                        icon = Icons.Outlined.VerifiedUser,
                        title = "Verifiable Safety Numbers",
                        description = "Compare your 60-digit Safety Number with any contact at any time to verify no third party can intercept your conversation.",
                    )
                }

                // 4. Copyright Footer
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "Copyright © 2026 CH4_Ezio",
                        color = Color(0xFFECEFF4).copy(alpha = 0.78f),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Copyright © 2026 Moonlit Haze",
                        color = Color(0xFFECEFF4).copy(alpha = 0.68f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "All rights reserved • Built for privacy",
                        color = PiccioColors.DarkTextSecondary,
                        fontSize = 11.sp,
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
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.5.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, top = 2.dp),
    )
}

@Composable
private fun AboutHairline() {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = Color.White.copy(alpha = 0.06f),
        modifier = Modifier.padding(start = 44.dp),
    )
}

@Composable
private fun SafetyFactRow(
    icon: ImageVector,
    title: String,
    description: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = PiccioColors.SoftActionIcon,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color(0xFFECEFF4),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                color = PiccioColors.DarkTextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.5.sp,
            )
        }
    }
}
