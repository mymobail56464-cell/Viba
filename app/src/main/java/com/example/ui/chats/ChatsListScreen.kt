package com.example.ui.chats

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppLanguage
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.localization.BivaLocalization
import com.example.localization.InternationalSupport
import com.example.ui.components.BivaStateContent
import com.example.ui.components.UserAvatar
import com.example.ui.theme.BivaViolet
import com.example.viewmodel.BivaMainViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsListScreen(
    viewModel: BivaMainViewModel,
    language: AppLanguage,
    onOpenChat: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val strings = BivaLocalization.forLanguage(language)
    val conversationsState by viewModel.conversations.collectAsStateWithLifecycle()
    val creatorsState by viewModel.creators.collectAsStateWithLifecycle()
    val blockedUsers by viewModel.blockedUsers.collectAsStateWithLifecycle()
    val blockedSet = remember(blockedUsers) { blockedUsers.map { it.blockedUid }.toSet() }

    val profilesMap = remember(creatorsState) {
        ((creatorsState as? UiState.Success)?.data ?: emptyList<PublicProfile>())
            .associateBy { it.userId }
    }

    var showNewGroupDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.chatsTab) }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showNewGroupDialog = true },
                containerColor = BivaViolet,
                contentColor = Color.White,
                modifier = Modifier.testTag("new_chat_fab")
            ) {
                Icon(Icons.Filled.AddComment, contentDescription = "New Chat or Group")
            }
        }
    ) { innerPadding ->
        BivaStateContent(state = conversationsState) { conversations ->
            val visible = conversations.filter { conv ->
                conv.type == "group" || conv.participantUids.none { it != viewModel.currentUserId && it in blockedSet }
            }
            if (visible.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Filled.ChatBubbleOutline,
                            contentDescription = null,
                            tint = BivaViolet,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(strings.noMessagesYet, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Tap + to start a 1-on-1 or group conversation",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(visible, key = { it.id }) { conv ->
                        val otherUid = conv.participantUids.firstOrNull { it != viewModel.currentUserId }
                        val otherProfile = otherUid?.let { profilesMap[it] }
                        val title = if (conv.type == "group") {
                            conv.title.ifBlank { "Biva Group" }
                        } else {
                            otherProfile?.displayName ?: "Biva Chat"
                        }
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenChat(conv.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (conv.type == "group") {
                                    Box(
                                        modifier = Modifier.size(48.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Filled.Group,
                                            contentDescription = "Group chat",
                                            tint = BivaViolet,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                } else {
                                    UserAvatar(
                                        displayName = title,
                                        avatarUrl = otherProfile?.avatarUrl.orEmpty(),
                                        size = 48.dp,
                                        isOnline = otherProfile?.presenceStatus == "online",
                                        showFounderRing = otherProfile?.founder == true
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Spacer(Modifier.height(2.dp))
                                    val typingActive = conv.typingUids.any { it != viewModel.currentUserId }
                                    Text(
                                        text = if (typingActive) "Typing..." else conv.lastMessageText.ifBlank { "Tap to chat" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (typingActive) BivaViolet else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = InternationalSupport.formatTimestamp(conv.lastMessageAt ?: conv.updatedAt, language),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewGroupDialog) {
        val availableUsers = ((creatorsState as? UiState.Success)?.data ?: emptyList())
            .filter { it.userId != viewModel.currentUserId }
        val selectedUids = remember { mutableStateListOf<String>() }
        var groupTitle by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showNewGroupDialog = false },
            title = { Text("Start Direct or Group Chat") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (selectedUids.size > 1) {
                        OutlinedTextField(
                            value = groupTitle,
                            onValueChange = { groupTitle = it },
                            label = { Text("Group Name") },
                            singleLine = true
                        )
                    }
                    if (availableUsers.isEmpty()) {
                        Text("No discoverable contacts available yet.")
                    } else {
                        LazyColumn(modifier = Modifier.height(220.dp)) {
                            items(availableUsers, key = { it.userId }) { user ->
                                val checked = user.userId in selectedUids
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (checked) selectedUids.remove(user.userId)
                                            else selectedUids.add(user.userId)
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = {
                                            if (checked) selectedUids.remove(user.userId)
                                            else selectedUids.add(user.userId)
                                        }
                                    )
                                    Column {
                                        Text(user.displayName, style = MaterialTheme.typography.bodyMedium)
                                        Text("@${user.bivaId}", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = selectedUids.isNotEmpty(),
                    onClick = {
                        scope.launch {
                            val result = if (selectedUids.size == 1) {
                                viewModel.messagingRepository.getOrCreateDirectConversation(selectedUids.first())
                            } else {
                                viewModel.messagingRepository.createGroupConversation(groupTitle, selectedUids.toList())
                            }
                            result.onSuccess { convId ->
                                showNewGroupDialog = false
                                onOpenChat(convId)
                            }.onFailure {
                                viewModel.emitMessage(it.localizedMessage ?: "Failed to create chat")
                            }
                        }
                    }
                ) {
                    Text(if (selectedUids.size > 1) "Create Group" else "Open Chat")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewGroupDialog = false }) { Text("Cancel") }
            }
        )
    }
}
