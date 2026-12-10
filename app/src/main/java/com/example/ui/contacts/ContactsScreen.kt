package com.example.ui.contacts

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppLanguage
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.localization.BivaLocalization
import com.example.ui.components.BivaStateContent
import com.example.ui.components.ProfileDisplayNameRow
import com.example.ui.components.UserAvatar
import com.example.viewmodel.BivaMainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsScreen(
    viewModel: BivaMainViewModel,
    language: AppLanguage,
    onOpenProfile: (String) -> Unit,
    onStartChat: (String) -> Unit,
    onStartCall: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val strings = BivaLocalization.forLanguage(language)

    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val creatorsState by viewModel.creators.collectAsStateWithLifecycle()
    val friends by viewModel.friends.collectAsStateWithLifecycle()
    val phoneMatches by viewModel.phoneMatches.collectAsStateWithLifecycle()
    val followingIds by viewModel.followingIds.collectAsStateWithLifecycle()

    var showContactsConsentDialog by remember { mutableStateOf(false) }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.discoverPhoneContacts(context)
        } else {
            viewModel.emitMessage("Contacts permission denied. You can still search by @bivaId.")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.contactsTab) },
                actions = {
                    OutlinedButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.READ_CONTACTS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                viewModel.discoverPhoneContacts(context)
                            } else {
                                showContactsConsentDialog = true
                            }
                        },
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .testTag("discover_phone_contacts_button")
                    ) {
                        Icon(Icons.Filled.Contacts, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Find Contacts", style = MaterialTheme.typography.labelSmall)
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { viewModel.updateSearchQuery(it) },
                    label = { Text(strings.searchHint) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contacts_search_input")
                )
            }

            if (phoneMatches.isNotEmpty()) {
                item {
                    Text(
                        text = "Matched Phone Contacts (${phoneMatches.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                items(phoneMatches, key = { it.id }) { match ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenProfile(match.userId) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserAvatar(displayName = match.displayName, avatarUrl = "", size = 42.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(match.displayName, style = MaterialTheme.typography.titleMedium)
                                Text("@${match.bivaId}", style = MaterialTheme.typography.labelMedium)
                            }
                            IconButton(onClick = { onStartChat(match.userId) }) {
                                Icon(Icons.Filled.Chat, contentDescription = strings.message)
                            }
                        }
                    }
                }
            }

            if (friends.isNotEmpty()) {
                item {
                    Text(
                        text = "Friends (${friends.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                items(friends, key = { it.friendUid }) { friend ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenProfile(friend.friendUid) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserAvatar(displayName = friend.displayName, avatarUrl = friend.avatarUrl, size = 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(friend.displayName, style = MaterialTheme.typography.titleMedium)
                                Text("@${friend.bivaId}", style = MaterialTheme.typography.labelMedium)
                            }
                            IconButton(onClick = { onStartChat(friend.friendUid) }) {
                                Icon(Icons.Filled.Chat, contentDescription = strings.message)
                            }
                            IconButton(onClick = { onStartCall(friend.friendUid, false) }) {
                                Icon(Icons.Filled.Call, contentDescription = strings.voiceCall)
                            }
                            IconButton(onClick = { viewModel.removeFriend(friend.friendUid) }) {
                                Icon(Icons.Filled.PersonRemove, contentDescription = "Remove friend")
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (query.isBlank()) "Global Directory & Creators" else "Search Results",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (query.isNotBlank()) {
                val filtered = searchResults.filter { it.userId != viewModel.currentUserId }
                if (filtered.isEmpty()) {
                    item {
                        Text(
                            text = "No Biva Connect users matched \"$query\".",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(filtered, key = { it.userId }) { user ->
                        DirectoryUserCard(
                            user = user,
                            isFollowing = user.userId in followingIds,
                            strings = strings,
                            onOpenProfile = { onOpenProfile(user.userId) },
                            onToggleFollow = { viewModel.toggleFollow(user, user.userId in followingIds) },
                            onAddFriend = { viewModel.addFriend(user) },
                            onChat = { onStartChat(user.userId) }
                        )
                    }
                }
            } else {
                when (val state = creatorsState) {
                    is UiState.Loading, is UiState.Error -> {
                        item { BivaStateContent(state = state) {} }
                    }
                    is UiState.Success -> {
                        val list = state.data.filter { it.userId != viewModel.currentUserId }
                        items(list, key = { it.userId }) { user ->
                            DirectoryUserCard(
                                user = user,
                                isFollowing = user.userId in followingIds,
                                strings = strings,
                                onOpenProfile = { onOpenProfile(user.userId) },
                                onToggleFollow = { viewModel.toggleFollow(user, user.userId in followingIds) },
                                onAddFriend = { viewModel.addFriend(user) },
                                onChat = { onStartChat(user.userId) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showContactsConsentDialog) {
        AlertDialog(
            onDismissRequest = { showContactsConsentDialog = false },
            title = { Text("Privacy-Preserving Contact Discovery") },
            text = {
                Text(
                    "Biva Connect never uploads your raw phonebook. Only one-way cryptographic SHA-256 hashes of phone numbers are checked against discoverable users."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showContactsConsentDialog = false
                        contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    }
                ) {
                    Text("Allow & Match")
                }
            },
            dismissButton = {
                TextButton(onClick = { showContactsConsentDialog = false }) { Text("Not Now") }
            }
        )
    }
}

@Composable
private fun DirectoryUserCard(
    user: PublicProfile,
    isFollowing: Boolean,
    strings: com.example.localization.BivaStrings,
    onOpenProfile: () -> Unit,
    onToggleFollow: () -> Unit,
    onAddFriend: () -> Unit,
    onChat: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenProfile)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            UserAvatar(
                displayName = user.displayName,
                avatarUrl = user.avatarUrl,
                size = 46.dp,
                isOnline = user.presenceStatus == "online",
                showFounderRing = user.founder
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                ProfileDisplayNameRow(user)
                Text(
                    text = "@${user.bivaId}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onAddFriend) {
                Icon(Icons.Filled.PersonAdd, contentDescription = "Add friend")
            }
            IconButton(onClick = onChat) {
                Icon(Icons.Filled.Chat, contentDescription = strings.message)
            }
            TextButton(onClick = onToggleFollow) {
                Text(if (isFollowing) strings.following else strings.follow)
            }
        }
    }
}
