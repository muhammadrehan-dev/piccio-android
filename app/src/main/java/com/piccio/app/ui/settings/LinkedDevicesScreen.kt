package com.piccio.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piccio.app.core.di.AppContainer
import com.piccio.app.data.model.LinkedDevice
import com.piccio.app.ui.theme.PiccioColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkedDevicesScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    var devices by remember { mutableStateOf<List<LinkedDevice>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun reload() {
        scope.launch {
            loading = true
            error = null
            runCatching { container.authRepo.getDevices() }
                .onSuccess { devices = it; loading = false }
                .onFailure { error = it.message; loading = false }
        }
    }

    LaunchedEffect(Unit) { reload() }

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
                title = { Text("Linked Devices") },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                loading -> CircularProgressIndicator(
                    color = PiccioColors.Primary,
                    modifier = Modifier.align(Alignment.Center),
                )

                error != null -> Text(
                    error!!,
                    color = PiccioColors.Danger,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                )

                else -> LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(devices, key = { it.id }) { d ->
                        Card(colors = CardDefaults.cardColors(containerColor = PiccioColors.DarkCard)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    if (d.platform.equals("android", true)) Icons.Rounded.PhoneAndroid
                                    else Icons.Rounded.DevicesOther,
                                    null,
                                    tint = if (d.isCurrent) PiccioColors.Primary else PiccioColors.DarkTextSecondary,
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            d.deviceName,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (d.isCurrent) {
                                            Spacer(Modifier.width(8.dp))
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(PiccioColors.Primary.copy(alpha = 0.2f))
                                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                            ) {
                                                Text(
                                                    "This device",
                                                    fontSize = 11.sp,
                                                    color = PiccioColors.PrimaryLight,
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        "${d.platform.uppercase()} • ${d.lastSeenAt ?: "Active"}",
                                        fontSize = 12.sp,
                                        color = PiccioColors.DarkTextSecondary,
                                    )
                                }
                                if (!d.isCurrent) {
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                runCatching { container.authRepo.revokeDevice(d.id) }
                                                    .onSuccess {
                                                        onShowMessage("Revoked ${d.deviceName}")
                                                        reload()
                                                    }
                                                    .onFailure { onShowMessage("Revoke failed: ${it.message}") }
                                            }
                                        },
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            "Revoke",
                                            tint = PiccioColors.Danger,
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
