package com.piccio.app.ui.groups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piccio.app.core.di.AppContainer
import com.piccio.app.data.model.GroupDetail
import com.piccio.app.data.model.PublicUser
import com.piccio.app.ui.chats.UserSearchScreen
import com.piccio.app.ui.theme.PiccioColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateGroupScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onGroupCreated: (GroupDetail) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var members by remember { mutableStateOf<List<PublicUser>>(emptyList()) }
    var pickingMember by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    if (pickingMember) {
        UserSearchScreen(
            container = container,
            onBack = { pickingMember = false },
            onSelectUser = { user ->
                if (members.none { it.id == user.id }) {
                    members = members + user
                }
                pickingMember = false
            },
        )
        return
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
                title = { Text("New Encrypted Group") },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Group Name") },
                leadingIcon = { Icon(Icons.Rounded.Groups, null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description (optional)") },
                leadingIcon = { Icon(Icons.Rounded.Info, null) },
                maxLines = 2,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Members (${members.size})",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                )
                TextButton(onClick = { pickingMember = true }) {
                    Icon(Icons.Rounded.PersonAdd, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Member")
                }
            }
            if (members.isEmpty()) {
                Text(
                    "Tap Add Member to search contacts. Signal Sender Keys & SFrame group call keys distribute automatically over 1:1 E2EE.",
                    fontSize = 13.sp,
                    color = PiccioColors.DarkTextSecondary,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    members.forEach { m ->
                        InputChip(
                            selected = true,
                            onClick = { members = members.filterNot { it.id == m.id } },
                            label = { Text(m.bestName) },
                            trailingIcon = {
                                Icon(Icons.Rounded.Close, "Remove", modifier = Modifier.size(16.dp))
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(26.dp))
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        onShowMessage("Enter a group name")
                        return@Button
                    }
                    scope.launch {
                        creating = true
                        runCatching {
                            container.groupRepo.createGroup(
                                name = trimmed,
                                description = description.trim().ifEmpty { null },
                                memberIds = members.map { it.id },
                            )
                        }.onSuccess { detail ->
                            onGroupCreated(detail)
                        }.onFailure {
                            creating = false
                            onShowMessage("Failed to create group: ${it.message}")
                        }
                    }
                },
                enabled = !creating,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PiccioColors.Primary,
                    contentColor = Color.White,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                if (creating) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Creating & Distributing Keys…")
                } else {
                    Icon(Icons.Rounded.Lock, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Create E2EE Group", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
