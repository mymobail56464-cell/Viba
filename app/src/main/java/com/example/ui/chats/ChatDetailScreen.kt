package com.example.ui.chats

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Reply
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.model.AppLanguage
import com.example.data.model.ChatMessage
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.localization.BivaLocalization
import com.example.localization.InternationalSupport
import com.example.media.VoiceRecorderManager
import com.example.ui.theme.BivaCyan
import com.example.ui.theme.BivaViolet
import com.example.viewmodel.BivaMainViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatDetailScreen(
    conversationId: String,
    viewModel: BivaMainViewModel,
    language: AppLanguage,
    lowDataMode: Boolean,
    onBack: () -> Unit,
    onStartCall: (participantUids: List<String>, isVideo: Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strings = BivaLocalization.forLanguage(language)
    val listState = rememberLazyListState()

    val conversation by remember(conversationId) {
        viewModel.messagingRepository.observeConversation(conversationId)
    }.collectAsStateWithLifecycle(initialValue = null)

    val messages by remember(conversationId) {
        viewModel.messagingRepository.observeMessages(conversationId, viewModel.currentUserId)
    }.collectAsStateWithLifecycle(initialValue = emptyList<ChatMessage>())

    val myProfileState by viewModel.myProfile.collectAsStateWithLifecycle()
    val myProfile = (myProfileState as? UiState.Success)?.data
    val myPrivate by viewModel.myPrivateInfo.collectAsStateWithLifecycle()
    val creatorsState by viewModel.creators.collectAsStateWithLifecycle()
    val uploadState by viewModel.uploadState.collectAsStateWithLifecycle()

    val profilesMap = remember(creatorsState) {
        ((creatorsState as? UiState.Success)?.data ?: emptyList<PublicProfile>())
            .associateBy { it.userId }
    }

    val voiceManager = remember(context) { VoiceRecorderManager(context) }
    DisposableEffect(voiceManager) {
        onDispose {
            voiceManager.stopRecording()
            voiceManager.stopPlayback()
        }
    }

    var messageInput by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedActionMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var playingVoiceId by remember { mutableStateOf<String?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }

    val sendReadReceipts = myPrivate?.readReceiptsEnabled ?: true
    LaunchedEffect(messages, sendReadReceipts) {
        if (messages.isNotEmpty()) {
            viewModel.messagingRepository.markMessagesDeliveredAndRead(
                conversationId = conversationId,
                messages = messages,
                sendReadReceipt = sendReadReceipts
            )
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    LaunchedEffect(messageInput) {
        if (messageInput.isNotBlank()) {
            viewModel.messagingRepository.setTypingIndicator(conversationId, true)
            delay(1800)
            viewModel.messagingRepository.setTypingIndicator(conversationId, false)
        } else {
            viewModel.messagingRepository.setTypingIndicator(conversationId, false)
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val conv = conversation ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            viewModel.sendMediaChatMessage(
                conversationId = conversationId,
                participantUids = conv.participantUids,
                senderName = myProfile?.displayName ?: "Biva User",
                type = "image",
                uri = uri,
                lowDataMode = lowDataMode,
                replyToId = replyTarget?.id.orEmpty(),
                replyPreview = replyTarget?.text.orEmpty()
            )
            replyTarget = null
        }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val conv = conversation ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            viewModel.sendMediaChatMessage(
                conversationId = conversationId,
                participantUids = conv.participantUids,
                senderName = myProfile?.displayName ?: "Biva User",
                type = "video",
                uri = uri,
                lowDataMode = lowDataMode,
                replyToId = replyTarget?.id.orEmpty(),
                replyPreview = replyTarget?.text.orEmpty()
            )
            replyTarget = null
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceManager.startRecording(lowDataMode)
                .onSuccess { isRecordingVoice = true }
                .onFailure { viewModel.emitMessage("Microphone unavailable") }
        } else {
            viewModel.emitMessage("Microphone permission is needed for voice messages")
        }
    }

    val conv = conversation
    val otherParticipants = conv?.participantUids?.filter { it != viewModel.currentUserId }.orEmpty()
    val headerTitle = when {
        conv == null -> strings.chatsTab
        conv.type == "group" -> conv.title.ifBlank { "Biva Group (${conv.participantUids.size})" }
        else -> otherParticipants.firstOrNull()?.let { profilesMap[it]?.displayName } ?: "Direct Chat"
    }
    val someoneTyping = conv?.typingUids?.any { it != viewModel.currentUserId } == true

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(headerTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (someoneTyping) {
                            Text("Typing...", style = MaterialTheme.typography.labelSmall, color = BivaViolet)
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (otherParticipants.isNotEmpty()) {
                        IconButton(
                            onClick = { onStartCall(otherParticipants, false) },
                            modifier = Modifier.testTag("chat_voice_call_button")
                        ) {
                            Icon(Icons.Filled.Call, contentDescription = strings.voiceCall)
                        }
                        IconButton(
                            onClick = { onStartCall(otherParticipants, true) },
                            modifier = Modifier.testTag("chat_video_call_button")
                        ) {
                            Icon(Icons.Filled.Videocam, contentDescription = strings.videoCall)
                        }
                    }
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            otherParticipants.firstOrNull()?.let { uid ->
                                profilesMap[uid]?.let { target ->
                                    DropdownMenuItem(
                                        text = { Text("Block @${target.bivaId}") },
                                        onClick = {
                                            showOverflowMenu = false
                                            viewModel.blockUser(target)
                                            onBack()
                                        }
                                    )
                                }
                            }
                            DropdownMenuItem(
                                text = { Text("Report Conversation") },
                                onClick = {
                                    showOverflowMenu = false
                                    showReportDialog = true
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            if (uploadState.active) {
                LinearProgressIndicator(
                    progress = { uploadState.progressFraction },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    val isMine = msg.senderId == viewModel.currentUserId
                    val isReadByOther = msg.readByUids.any { it != viewModel.currentUserId }
                    val isDeliveredToOther = msg.deliveredToUids.any { it != viewModel.currentUserId }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 18.dp,
                                topEnd = 18.dp,
                                bottomStart = if (isMine) 18.dp else 4.dp,
                                bottomEnd = if (isMine) 4.dp else 18.dp
                            ),
                            color = if (isMine) BivaViolet else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .widthIn(max = 290.dp)
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = { selectedActionMessage = msg }
                                )
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                if (!isMine && conv?.type == "group") {
                                    Text(
                                        text = msg.senderName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BivaCyan
                                    )
                                }
                                if (msg.replyPreview.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color.Black.copy(alpha = 0.16f),
                                        modifier = Modifier.padding(bottom = 6.dp)
                                    ) {
                                        Text(
                                            text = "↩ ${msg.replyPreview}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isMine) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            modifier = Modifier.padding(6.dp)
                                        )
                                    }
                                }
                                if (msg.deleted) {
                                    Text(
                                        text = "Message deleted",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isMine) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    when (msg.type) {
                                        "image" -> {
                                            AsyncImage(
                                                model = msg.mediaUrl,
                                                contentDescription = "Shared photo",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(170.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                            )
                                        }
                                        "video" -> {
                                            Text(
                                                text = "🎥 Video attachment",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        "voice" -> {
                                            val playing = playingVoiceId == msg.id
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.clickable {
                                                    if (playing) {
                                                        voiceManager.stopPlayback()
                                                        playingVoiceId = null
                                                    } else if (msg.mediaUrl.isNotBlank()) {
                                                        playingVoiceId = msg.id
                                                        voiceManager.playUrl(
                                                            url = msg.mediaUrl,
                                                            onFinished = { playingVoiceId = null },
                                                            onError = { playingVoiceId = null; viewModel.emitMessage(it) }
                                                        )
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    if (playing) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                                    contentDescription = "Play voice message",
                                                    tint = if (isMine) Color.White else BivaViolet
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = "Voice message (${msg.durationSec}s)",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                    if (msg.text.isNotBlank()) {
                                        Text(
                                            text = msg.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.End,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = InternationalSupport.formatTimestamp(msg.createdAt, language),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isMine) Color.White.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (isMine) {
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            Icons.Filled.DoneAll,
                                            contentDescription = if (isReadByOther) "Read" else "Delivered",
                                            tint = if (isReadByOther) BivaCyan else if (isDeliveredToOther) Color.White else Color.White.copy(alpha = 0.55f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Emoji Quick Bar
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(listOf("❤️", "😂", "👍", "🔥", "🎉", "🙏", "👋")) { emoji ->
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable { messageInput += emoji }
                    ) {
                        Text(emoji, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                    }
                }
            }

            // Reply Quote Bar
            val reply = replyTarget
            if (reply != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Reply, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Replying to ${reply.senderName}: ${reply.text.ifBlank { reply.type }}",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { replyTarget = null }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = "Cancel reply", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Composer Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    IconButton(onClick = { showAttachMenu = true }) {
                        Icon(Icons.Filled.AttachFile, contentDescription = "Attach media")
                    }
                    DropdownMenu(expanded = showAttachMenu, onDismissRequest = { showAttachMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Photo (Photo Picker)") },
                            onClick = {
                                showAttachMenu = false
                                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Video (Photo Picker)") },
                            onClick = {
                                showAttachMenu = false
                                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            }
                        )
                    }
                }

                IconButton(
                    onClick = {
                        if (isRecordingVoice) {
                            val (file, sec) = voiceManager.stopRecording()
                            isRecordingVoice = false
                            val convNow = conversation
                            if (file != null && convNow != null) {
                                viewModel.sendMediaChatMessage(
                                    conversationId = conversationId,
                                    participantUids = convNow.participantUids,
                                    senderName = myProfile?.displayName ?: "Biva User",
                                    type = "voice",
                                    uri = null,
                                    audioFile = file,
                                    durationSec = sec,
                                    lowDataMode = lowDataMode
                                )
                            }
                        } else {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                voiceManager.startRecording(lowDataMode)
                                    .onSuccess { isRecordingVoice = true }
                                    .onFailure { viewModel.emitMessage("Microphone unavailable") }
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    },
                    modifier = Modifier.testTag("chat_voice_record_button")
                ) {
                    Icon(
                        imageVector = if (isRecordingVoice) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = if (isRecordingVoice) "Stop & Send Voice" else "Record Voice Note",
                        tint = if (isRecordingVoice) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = messageInput,
                    onValueChange = { messageInput = it },
                    placeholder = { Text(if (isRecordingVoice) "Recording voice note..." else strings.typeMessageHint) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_message_input")
                )

                Spacer(Modifier.width(6.dp))

                IconButton(
                    enabled = messageInput.isNotBlank() && conv != null,
                    onClick = {
                        val convNow = conv ?: return@IconButton
                        val txt = messageInput
                        val replyObj = replyTarget
                        messageInput = ""
                        replyTarget = null
                        scope.launch {
                            viewModel.messagingRepository.sendMessage(
                                conversationId = conversationId,
                                participantUids = convNow.participantUids,
                                senderName = myProfile?.displayName ?: "Biva User",
                                text = txt,
                                type = "text",
                                replyToId = replyObj?.id.orEmpty(),
                                replyPreview = replyObj?.text.orEmpty()
                            )
                        }
                    },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(BivaViolet)
                        .testTag("chat_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White)
                }
            }
        }
    }

    val actionMsg = selectedActionMessage
    if (actionMsg != null) {
        AlertDialog(
            onDismissRequest = { selectedActionMessage = null },
            title = { Text("Message Options") },
            text = { Text(actionMsg.text.ifBlank { actionMsg.type }) },
            confirmButton = {
                TextButton(
                    onClick = {
                        replyTarget = actionMsg
                        selectedActionMessage = null
                    }
                ) {
                    Icon(Icons.Filled.Reply, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Reply")
                }
            },
            dismissButton = {
                if (actionMsg.senderId == viewModel.currentUserId && !actionMsg.deleted) {
                    TextButton(
                        onClick = {
                            scope.launch {
                                viewModel.messagingRepository.deleteOwnMessage(conversationId, actionMsg.id)
                            }
                            selectedActionMessage = null
                        }
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(4.dp))
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        )
    }

    if (showReportDialog && otherParticipants.isNotEmpty()) {
        var details by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report User") },
            text = {
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text("Describe the issue") }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.reportUser(otherParticipants.first(), conversationId, "Chat Abuse", details)
                        showReportDialog = false
                    }
                ) { Text("Submit") }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) { Text("Cancel") }
            }
        )
    }
}
