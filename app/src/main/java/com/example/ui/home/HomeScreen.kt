package com.example.ui.home

import android.content.Intent
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.model.AppLanguage
import com.example.data.model.FeedPost
import com.example.data.model.PostComment
import com.example.data.model.PublicProfile
import com.example.data.model.StoryItem
import com.example.data.model.UiState
import com.example.localization.BivaLocalization
import com.example.localization.InternationalSupport
import com.example.ui.components.BivaConnectLogo
import com.example.ui.components.BivaStateContent
import com.example.ui.components.FounderBadgePill
import com.example.ui.components.LowDataStatusChip
import com.example.ui.components.ProfileDisplayNameRow
import com.example.ui.components.UserAvatar
import com.example.ui.components.VerifiedBadgeIcon
import com.example.ui.theme.BivaCyan
import com.example.ui.theme.BivaDeepBlue
import com.example.ui.theme.BivaViolet
import com.example.viewmodel.BivaMainViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: BivaMainViewModel,
    language: AppLanguage,
    lowDataMode: Boolean,
    onOpenSearch: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onStartChat: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strings = BivaLocalization.forLanguage(language)

    val myProfileState by viewModel.myProfile.collectAsStateWithLifecycle()
    val myProfile = (myProfileState as? UiState.Success)?.data
    val creatorsState by viewModel.creators.collectAsStateWithLifecycle()
    val storiesState by viewModel.stories.collectAsStateWithLifecycle()
    val postsState by viewModel.feedPosts.collectAsStateWithLifecycle()
    val followingIds by viewModel.followingIds.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val networkHealth by viewModel.networkHealth.collectAsStateWithLifecycle()
    val uploadState by viewModel.uploadState.collectAsStateWithLifecycle()

    val unreadNotifications = notifications.count { !it.read }

    var showCreateSheet by remember { mutableStateOf(false) }
    var selectedStory by remember { mutableStateOf<StoryItem?>(null) }
    var activeCommentsPost by remember { mutableStateOf<FeedPost?>(null) }
    var playingVideoPostId by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { BivaConnectLogo() },
                actions = {
                    LowDataStatusChip(
                        lowDataMode = lowDataMode,
                        networkConnected = networkHealth.connected
                    )
                    IconButton(
                        onClick = onOpenSearch,
                        modifier = Modifier.testTag("home_search_button")
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = strings.searchHint)
                    }
                    IconButton(
                        onClick = onOpenNotifications,
                        modifier = Modifier.testTag("home_notifications_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadNotifications > 0) {
                                    Badge { Text(unreadNotifications.coerceAtMost(99).toString()) }
                                }
                            }
                        ) {
                            Icon(Icons.Filled.Notifications, contentDescription = strings.notificationsLabel)
                        }
                    }
                    if (myProfile != null) {
                        Box(
                            modifier = Modifier
                                .padding(end = 10.dp)
                                .clickable { onOpenProfile(myProfile.userId) }
                                .testTag("home_profile_shortcut")
                        ) {
                            UserAvatar(
                                displayName = myProfile.displayName,
                                avatarUrl = myProfile.avatarUrl,
                                size = 34.dp,
                                isOnline = true,
                                showFounderRing = myProfile.founder
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateSheet = true },
                containerColor = BivaViolet,
                contentColor = Color.White,
                modifier = Modifier.testTag("create_post_story_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Share Story or Post")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 88.dp)
        ) {
            if (uploadState.active) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(uploadState.statusLabel, style = MaterialTheme.typography.labelSmall)
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { uploadState.progressFraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Biva Connect Premium Status Hero Card
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(BivaDeepBlue, BivaViolet, BivaCyan.copy(alpha = 0.85f))
                                )
                            )
                            .padding(18.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (myProfile?.founder == true) {
                                        "Welcome back, Founder ${myProfile.displayName}"
                                    } else {
                                        myProfile?.displayName?.let { "Welcome, $it" } ?: strings.appName
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color.White.copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        text = if (lowDataMode) "LOW DATA" else networkHealth.recommendedQuality.wireValue.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Text(
                                text = strings.tagline,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.88f)
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color.White,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable { showCreateSheet = true }
                                ) {
                                    Text(
                                        text = "+ ${strings.addStory}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = BivaDeepBlue,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color.White.copy(alpha = 0.16f),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable { viewModel.setLowDataMode(!lowDataMode) }
                                ) {
                                    Text(
                                        text = if (lowDataMode) "${strings.lowDataMode}: ON" else "${strings.lowDataMode}: OFF",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Stories Strip
            item {
                Text(
                    text = strings.storiesTitle,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                BivaStateContent(state = storiesState) { stories ->
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(74.dp)
                                    .clickable { showCreateSheet = true }
                                    .testTag("add_story_tile")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(listOf(BivaDeepBlue, BivaViolet))
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.Add,
                                        contentDescription = strings.addStory,
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = strings.addStory,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        items(stories, key = { it.id }) { story ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(74.dp)
                                    .clickable { selectedStory = story }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .border(
                                            2.5.dp,
                                            Brush.linearGradient(listOf(BivaViolet, BivaCyan)),
                                            CircleShape
                                        )
                                        .padding(4.dp)
                                        .clip(CircleShape)
                                        .background(BivaDeepBlue),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (story.mediaUrl.isNotBlank() && story.mediaType == "photo") {
                                        AsyncImage(
                                            model = story.mediaUrl,
                                            contentDescription = story.authorName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Text(
                                            text = story.authorName.take(2).uppercase(),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = story.authorName.split(" ").firstOrNull() ?: story.authorBivaId,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (story.authorVerified) {
                                        Spacer(Modifier.width(2.dp))
                                        VerifiedBadgeIcon(size = 12.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Recently Active & Recommended Creators (including Founder @robinbro69)
            item {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = strings.recommendedCreators,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
                BivaStateContent(state = creatorsState) { creators ->
                    val otherCreators = creators.filter { it.userId != viewModel.currentUserId }
                    if (otherCreators.isEmpty()) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Text(
                                text = "Invite friends or explore @bivaId handles in Contacts to connect.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(otherCreators, key = { it.userId }) { creator ->
                                val isFollowing = creator.userId in followingIds
                                Card(
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier
                                        .width(220.dp)
                                        .clickable { onOpenProfile(creator.userId) }
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            UserAvatar(
                                                displayName = creator.displayName,
                                                avatarUrl = creator.avatarUrl,
                                                size = 44.dp,
                                                isOnline = creator.presenceStatus == "online",
                                                showFounderRing = creator.founder
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                ProfileDisplayNameRow(creator)
                                                Text(
                                                    text = "@${creator.bivaId}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        if (creator.creatorAttribution.isNotBlank()) {
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                text = creator.creatorAttribution,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = BivaViolet
                                            )
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = { viewModel.toggleFollow(creator, isFollowing) },
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(
                                                    text = if (isFollowing) strings.following else strings.follow,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = { onStartChat(creator.userId) },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Text(strings.message, style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Video & Photo Community Feed
            item {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = strings.videoFeed,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            when (val state = postsState) {
                is UiState.Loading, is UiState.Error -> {
                    item { BivaStateContent(state = state) {} }
                }
                is UiState.Success -> {
                    if (state.data.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                shape = RoundedCornerShape(20.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        Icons.Filled.VideoCall,
                                        contentDescription = null,
                                        tint = BivaViolet,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = "Share the first photo or video on Biva Connect",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Tap + below to publish a photo, video, or story with adaptive upload compression.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(state.data, key = { it.id }) { post ->
                            FeedPostCard(
                                post = post,
                                isOwner = post.authorId == viewModel.currentUserId,
                                isVideoPlaying = playingVideoPostId == post.id,
                                lowDataMode = lowDataMode,
                                language = language,
                                onAuthorClick = { onOpenProfile(post.authorId) },
                                onPlayVideo = { playingVideoPostId = post.id },
                                onLike = {
                                    scope.launch { viewModel.feedRepository.toggleLikePost(post) }
                                },
                                onComment = { activeCommentsPost = post },
                                onShare = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "${post.authorName} (@${post.authorBivaId}) on Biva Connect: ${post.caption}\n${post.mediaUrl}"
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share via Biva Connect"))
                                },
                                onDelete = {
                                    scope.launch { viewModel.feedRepository.deletePost(post.id) }
                                }
                            )
                        }
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                TextButton(onClick = { viewModel.loadMorePosts() }) {
                                    Text("Load more posts")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateSheet && myProfile != null) {
        CreateMediaSheet(
            author = myProfile,
            lowDataMode = lowDataMode,
            onDismiss = { showCreateSheet = false },
            onPublishPost = { caption, mediaType, uri, visibility ->
                viewModel.publishPost(myProfile, caption, mediaType, uri, visibility, lowDataMode)
                showCreateSheet = false
            },
            onPublishStory = { caption, mediaType, uri, visibility ->
                viewModel.publishStory(myProfile, caption, mediaType, uri, "#162466", visibility, lowDataMode)
                showCreateSheet = false
            }
        )
    }

    val storyToView = selectedStory
    if (storyToView != null && myProfile != null) {
        AlertDialog(
            onDismissRequest = { selectedStory = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(storyToView.authorName, fontWeight = FontWeight.Bold)
                    if (storyToView.authorVerified) {
                        Spacer(Modifier.width(6.dp))
                        VerifiedBadgeIcon(size = 16.dp)
                    }
                    if (storyToView.authorFounder) {
                        Spacer(Modifier.width(6.dp))
                        FounderBadgePill()
                    }
                }
            },
            text = {
                Column {
                    if (storyToView.mediaUrl.isNotBlank() && storyToView.mediaType == "photo") {
                        AsyncImage(
                            model = storyToView.mediaUrl,
                            contentDescription = storyToView.caption,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    Text(storyToView.caption, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("❤️", "🔥", "👏", "🎉").forEach { emoji ->
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        viewModel.feedRepository.reactToStory(storyToView, myProfile.displayName, emoji)
                                    }
                                    viewModel.emitMessage("Reacted $emoji")
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(emoji)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (storyToView.authorId == viewModel.currentUserId) {
                    TextButton(
                        onClick = {
                            scope.launch { viewModel.feedRepository.deleteStory(storyToView.id) }
                            selectedStory = null
                        }
                    ) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = { selectedStory = null }) {
                    Text("Close")
                }
            }
        )
    }

    val commentPost = activeCommentsPost
    if (commentPost != null && myProfile != null) {
        CommentsSheet(
            post = commentPost,
            author = myProfile,
            viewModel = viewModel,
            onDismiss = { activeCommentsPost = null }
        )
    }
}

@Composable
private fun FeedPostCard(
    post: FeedPost,
    isOwner: Boolean,
    isVideoPlaying: Boolean,
    lowDataMode: Boolean,
    language: AppLanguage,
    onAuthorClick: () -> Unit,
    onPlayVideo: () -> Unit,
    onLike: () -> Unit,
    onComment: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onAuthorClick),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatar(
                    displayName = post.authorName,
                    avatarUrl = "",
                    size = 40.dp,
                    showFounderRing = post.authorFounder
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(post.authorName, style = MaterialTheme.typography.titleMedium)
                        if (post.authorVerified) {
                            Spacer(Modifier.width(5.dp))
                            VerifiedBadgeIcon(size = 16.dp)
                        }
                        if (post.authorFounder) {
                            Spacer(Modifier.width(5.dp))
                            FounderBadgePill()
                        }
                    }
                    Text(
                        text = "@${post.authorBivaId} · ${InternationalSupport.formatDateTime(post.createdAt, language)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isOwner) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete post")
                    }
                }
            }

            if (post.caption.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(post.caption, style = MaterialTheme.typography.bodyLarge)
            }

            Spacer(Modifier.height(10.dp))

            if (post.mediaType == "video") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    if (isVideoPlaying && !lowDataMode) {
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    setVideoURI(Uri.parse(post.mediaUrl))
                                    setOnPreparedListener { mp ->
                                        mp.isLooping = true
                                        start()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        if (post.thumbnailUrl.isNotBlank()) {
                            AsyncImage(
                                model = post.thumbnailUrl,
                                contentDescription = post.caption,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier
                                .size(56.dp)
                                .clickable(onClick = onPlayVideo)
                        ) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = "Play video",
                                tint = Color.White,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                        if (lowDataMode) {
                            Text(
                                text = "Low Data Mode: Tap to load video",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(10.dp)
                            )
                        }
                    }
                }
            } else if (post.mediaUrl.isNotBlank()) {
                AsyncImage(
                    model = post.mediaUrl,
                    contentDescription = post.caption,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = onLike) {
                    Icon(
                        if (post.likesCount > 0) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "Like",
                        tint = if (post.likesCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("${post.likesCount}")
                }
                TextButton(onClick = onComment) {
                    Icon(Icons.Filled.ChatBubbleOutline, contentDescription = "Comments")
                    Spacer(Modifier.width(5.dp))
                    Text("${post.commentsCount}")
                }
                TextButton(onClick = onShare) {
                    Icon(Icons.Filled.Share, contentDescription = "Share")
                    Spacer(Modifier.width(5.dp))
                    Text("Share")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateMediaSheet(
    author: PublicProfile,
    lowDataMode: Boolean,
    onDismiss: () -> Unit,
    onPublishPost: (caption: String, mediaType: String, uri: Uri, visibility: String) -> Unit,
    onPublishStory: (caption: String, mediaType: String, uri: Uri?, visibility: String) -> Unit
) {
    var isStory by remember { mutableStateOf(false) }
    var caption by remember { mutableStateOf("") }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedMediaType by remember { mutableStateOf("photo") }
    var visibility by remember { mutableStateOf("public") }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            selectedUri = uri
            selectedMediaType = "photo"
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            selectedUri = uri
            selectedMediaType = "video"
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text(
                text = if (isStory) "Create Story" else "Publish Video or Photo Post",
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { isStory = false }) {
                    Text("Feed Post")
                }
                OutlinedButton(onClick = { isStory = true }) {
                    Text("Story")
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it },
                label = { Text("Caption (${author.displayName})") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                ) {
                    Text("Pick Photo")
                }
                OutlinedButton(
                    onClick = {
                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    }
                ) {
                    Text("Pick Video")
                }
            }
            if (selectedUri != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Selected $selectedMediaType (${if (lowDataMode) "Low-Data compression on" else "Standard quality"})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { visibility = "public" }) {
                    Text(if (visibility == "public") "✓ Public" else "Public")
                }
                TextButton(onClick = { visibility = "friends" }) {
                    Text(if (visibility == "friends") "✓ Friends Only" else "Friends Only")
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    val uri = selectedUri
                    if (isStory) {
                        onPublishStory(caption.ifBlank { "Shared a story" }, selectedMediaType, uri, visibility)
                    } else if (uri != null) {
                        onPublishPost(caption, selectedMediaType, uri, visibility)
                    }
                },
                enabled = isStory || selectedUri != null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isStory) "Share Story" else "Publish Post")
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommentsSheet(
    post: FeedPost,
    author: PublicProfile,
    viewModel: BivaMainViewModel,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val comments by remember(post.id) {
        viewModel.feedRepository.observeComments(post.id)
    }.collectAsStateWithLifecycle(initialValue = emptyList<PostComment>())
    var commentText by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("Comments (${comments.size})", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(10.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(comments, key = { it.id }) { item ->
                    Column {
                        Text(
                            text = "${item.authorName} (@${item.authorBivaId})",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Text(text = item.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = commentText,
                    onValueChange = { commentText = it },
                    placeholder = { Text("Add a comment...") },
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val txt = commentText
                        commentText = ""
                        scope.launch { viewModel.feedRepository.addComment(post, author, txt) }
                    }
                ) {
                    Text("Send")
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
