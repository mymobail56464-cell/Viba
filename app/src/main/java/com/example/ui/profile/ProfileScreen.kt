package com.example.ui.profile

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AppLanguage
import com.example.data.model.FeedPost
import com.example.data.model.PublicProfile
import com.example.data.model.StoryItem
import com.example.data.model.UiState
import com.example.localization.BivaLocalization
import com.example.ui.components.FounderBadgePill
import com.example.ui.components.ProfileDisplayNameRow
import com.example.ui.components.UserAvatar
import com.example.ui.theme.BivaDeepBlue
import com.example.ui.theme.BivaViolet
import com.example.viewmodel.BivaMainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    targetUserId: String,
    viewModel: BivaMainViewModel,
    language: AppLanguage,
    lowDataMode: Boolean,
    showBack: Boolean = false,
    onBack: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onStartChat: (String) -> Unit,
    onStartCall: (String, Boolean) -> Unit
) {
    val strings = BivaLocalization.forLanguage(language)
    val isSelf = targetUserId == viewModel.currentUserId

    val profile by remember(targetUserId) {
        viewModel.profileRepository.observePublicProfile(targetUserId)
    }.collectAsStateWithLifecycle(initialValue = null)

    val userPosts by remember(targetUserId) {
        viewModel.feedRepository.observeUserPosts(targetUserId)
    }.collectAsStateWithLifecycle(initialValue = emptyList<FeedPost>())

    val storiesState by viewModel.stories.collectAsStateWithLifecycle()
    val userStories = remember(storiesState, targetUserId) {
        (storiesState as? UiState.Success)?.data?.filter { it.authorId == targetUserId }.orEmpty()
    }
    val followingIds by viewModel.followingIds.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = profile?.let { "@${it.bivaId}" } ?: strings.profileTab,
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    if (showBack) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    if (isSelf) {
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("profile_settings_button")
                        ) {
                            Icon(Icons.Filled.Settings, contentDescription = strings.settingsTitle)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        val p = profile
        if (p == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text("Loading profile...", style = MaterialTheme.typography.bodyMedium)
            }
            return@Scaffold
        }

        val isFollowing = p.userId in followingIds

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 84.dp)
        ) {
            item {
                // Cover Photo
                Box(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(164.dp)
                    ) {
                        if (p.coverUrl.isNotBlank()) {
                            AsyncImage(
                                model = p.coverUrl,
                                contentDescription = "Cover photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.img_founder_cover),
                                contentDescription = "Profile cover",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, BivaDeepBlue.copy(alpha = 0.55f))
                                    )
                                )
                        )
                    }

                    Box(
                        modifier = Modifier
                            .padding(start = 20.dp)
                            .offset(y = 122.dp)
                    ) {
                        UserAvatar(
                            displayName = p.displayName,
                            avatarUrl = p.avatarUrl,
                            size = 84.dp,
                            isOnline = p.presenceStatus == "online",
                            showFounderRing = p.founder
                        )
                    }
                }

                Spacer(Modifier.height(50.dp))

                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    ProfileDisplayNameRow(p)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "@${p.bivaId}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )

                    if (p.founder || p.creatorAttribution.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = BivaViolet.copy(alpha = 0.12f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FounderBadgePill(label = strings.founderLabel)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = p.creatorAttribution.ifBlank { strings.createdByFounder },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = BivaViolet
                                )
                            }
                        }
                    }

                    if (p.bio.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(p.bio, style = MaterialTheme.typography.bodyMedium)
                    }

                    Spacer(Modifier.height(14.dp))

                    // Stats Row
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Column {
                            Text("${p.followersCount}", style = MaterialTheme.typography.titleLarge)
                            Text("Followers", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column {
                            Text("${p.followingCount}", style = MaterialTheme.typography.titleLarge)
                            Text("Following", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column {
                            Text("${userPosts.size}", style = MaterialTheme.typography.titleLarge)
                            Text("Posts", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    // Action Buttons
                    if (isSelf) {
                        Button(
                            onClick = { showEditDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_profile_button")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Edit Profile")
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { viewModel.toggleFollow(p, isFollowing) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_follow_button")
                            ) {
                                Text(if (isFollowing) strings.following else strings.follow)
                            }
                            OutlinedButton(
                                onClick = { onStartChat(p.userId) },
                                modifier = Modifier.testTag("profile_message_button")
                            ) {
                                Icon(Icons.Filled.Chat, contentDescription = strings.message, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.message)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onStartCall(p.userId, false) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_voice_call_button")
                            ) {
                                Icon(Icons.Filled.Call, contentDescription = strings.voiceCall, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.voiceCall)
                            }
                            OutlinedButton(
                                onClick = { onStartCall(p.userId, true) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_video_call_button")
                            ) {
                                Icon(Icons.Filled.Videocam, contentDescription = strings.videoCall, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.videoCall)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { viewModel.blockUser(p) }) {
                                Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Block")
                            }
                            TextButton(onClick = { showReportDialog = true }) {
                                Icon(Icons.Filled.Report, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Report")
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Posts (${userPosts.size})") })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Stories (${userStories.size})") })
                }
            }

            if (selectedTab == 0) {
                if (userPosts.isEmpty()) {
                    item {
                        Text(
                            text = "No public videos or photos shared yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                } else {
                    items(userPosts, key = { it.id }) { post ->
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                if (post.mediaUrl.isNotBlank() && post.mediaType == "photo") {
                                    AsyncImage(
                                        model = post.mediaUrl,
                                        contentDescription = post.caption,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(180.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                    )
                                    Spacer(Modifier.height(8.dp))
                                }
                                Text(post.caption.ifBlank { post.mediaType.uppercase() }, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${post.likesCount} likes · ${post.commentsCount} comments",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                if (userStories.isEmpty()) {
                    item {
                        Text(
                            text = "No active stories.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                } else {
                    items(userStories, key = { it.id }) { story ->
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(story.caption, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${story.reactionsCount} reactions",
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

    val p = profile
    if (showEditDialog && p != null) {
        EditProfileDialog(
            profile = p,
            onDismiss = { showEditDialog = false },
            onSave = { name, handle, bio, country, avatarUri, coverUri, discoverable ->
                viewModel.updateProfile(
                    displayName = name,
                    bivaId = handle,
                    bio = bio,
                    countryCode = country,
                    avatarUri = avatarUri,
                    coverUri = coverUri,
                    discoverable = discoverable,
                    lowDataMode = lowDataMode
                )
                showEditDialog = false
            }
        )
    }

    if (showReportDialog && p != null) {
        var reason by remember { mutableStateOf("Spam or Harassment") }
        var details by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report @${p.bivaId}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason") })
                    OutlinedTextField(value = details, onValueChange = { details = it }, label = { Text("Details") })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.reportUser(p.userId, reason = reason, details = details)
                        showReportDialog = false
                    }
                ) {
                    Text("Submit Report")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun EditProfileDialog(
    profile: PublicProfile,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        handle: String,
        bio: String,
        country: String,
        avatarUri: Uri?,
        coverUri: Uri?,
        discoverable: Boolean
    ) -> Unit
) {
    var displayName by remember { mutableStateOf(profile.displayName) }
    var bivaId by remember { mutableStateOf(profile.bivaId) }
    var bio by remember { mutableStateOf(profile.bio) }
    var countryCode by remember { mutableStateOf(profile.countryCode) }
    var discoverable by remember { mutableStateOf(profile.discoverable) }
    var avatarUri by remember { mutableStateOf<Uri?>(null) }
    var coverUri by remember { mutableStateOf<Uri?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) avatarUri = uri
    }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) coverUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Profile") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("Display Name") })
                OutlinedTextField(
                    value = bivaId,
                    onValueChange = { bivaId = it },
                    label = { Text("Unique Biva ID") },
                    enabled = !profile.founder
                )
                OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("Bio") })
                OutlinedTextField(value = countryCode, onValueChange = { countryCode = it }, label = { Text("Country Code (e.g. BD, SA)") })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    ) { Text(if (avatarUri == null) "Avatar Photo" else "Avatar ✓") }
                    OutlinedButton(
                        onClick = { coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    ) { Text(if (coverUri == null) "Cover Photo" else "Cover ✓") }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Discoverable in Search", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = discoverable, onCheckedChange = { discoverable = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(displayName, bivaId, bio, countryCode, avatarUri, coverUri, discoverable)
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
