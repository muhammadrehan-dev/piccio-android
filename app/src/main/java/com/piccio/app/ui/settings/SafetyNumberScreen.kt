package com.piccio.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piccio.app.core.di.AppContainer
import com.piccio.app.data.model.PublicUser
import com.piccio.app.ui.theme.PiccioColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SafetyNumberScreen(
    container: AppContainer,
    initialPeerUserId: String?,
    onBack: () -> Unit,
) {
    var localHex by remember { mutableStateOf<String?>(null) }
    var contacts by remember { mutableStateOf<List<PublicUser>>(emptyList()) }
    var selectedPeer by remember { mutableStateOf<PublicUser?>(null) }
    var safetyNumber by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var pickerExpanded by remember { mutableStateOf(false) }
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
        // Ensure we have the peer's latest active device identity key before computing the fingerprint
        runCatching { container.chatEngine.ensureSessionsForUser(peer.id, forceFetch = true) }
        safetyNumber = runCatching {
            container.signalEngine.generateSafetyNumber(me.id, peer.id)
        }.getOrNull()
    }

    Scaffold(
        containerColor = PiccioColors.DarkBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = PiccioColors.DarkCard),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                },
                title = { Text("Safety Number Verification") },
            )
        },
    ) { padding ->
        if (loading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = PiccioColors.Primary)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(
                    Icons.Rounded.VerifiedUser,
                    null,
                    tint = PiccioColors.Primary,
                    modifier = Modifier.size(56.dp),
                )
                Text(
                    "End-to-End Encryption Identity",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Compare this 60-digit safety number with your contact to verify no man-in-the-middle exists.",
                    fontSize = 13.sp,
                    color = PiccioColors.DarkTextSecondary,
                    textAlign = TextAlign.Center,
                )

                if (contacts.isNotEmpty()) {
                    Box {
                        OutlinedButton(
                            onClick = { pickerExpanded = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(selectedPeer?.let { "${it.bestName} (@${it.username})" } ?: "Select contact")
                        }
                        DropdownMenu(
                            expanded = pickerExpanded,
                            onDismissRequest = { pickerExpanded = false },
                        ) {
                            contacts.forEach { c ->
                                DropdownMenuItem(
                                    text = { Text("${c.bestName} (@${c.username})") },
                                    onClick = {
                                        selectedPeer = c
                                        pickerExpanded = false
                                    },
                                )
                            }
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = PiccioColors.DarkCard),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = safetyNumber
                                ?: "Exchange at least one encrypted message with this contact first to generate a safety number.",
                            fontFamily = if (safetyNumber != null) FontFamily.Monospace else FontFamily.Default,
                            fontSize = if (safetyNumber != null) 18.sp else 13.sp,
                            lineHeight = 28.sp,
                            textAlign = TextAlign.Center,
                            color = if (safetyNumber != null) PiccioColors.DarkTextPrimary else PiccioColors.DarkTextSecondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                        )
                    }

                    if (peerIdentityChanged) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF332018)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Safety Number Changed",
                                    color = Color(0xFFFFB74D),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                )
                                Text(
                                    text = "${selectedPeer?.bestName ?: "This contact"}'s identity key changed. Verify the 60-digit number above before continuing encrypted messaging.",
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 13.sp,
                                )
                                Button(
                                    onClick = {
                                        val p = selectedPeer ?: return@Button
                                        container.chatEngine.trustNewIdentityKey(p.id)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = PiccioColors.IosBlue),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Mark as Verified & Trust Key", color = Color.White)
                                }
                            }
                        }
                    }
                }

                if (localHex != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = PiccioColors.DarkCard),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                "Your Public Identity Key (Curve25519)",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                localHex!!,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = PiccioColors.DarkTextSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}
