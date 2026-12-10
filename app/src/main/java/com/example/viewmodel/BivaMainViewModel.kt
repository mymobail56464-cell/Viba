package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.appwrite.AuthRepository
import com.example.data.model.AppLanguage
import com.example.data.model.BlockedUser
import com.example.data.model.CallSession
import com.example.data.model.Conversation
import com.example.data.model.FeedPost
import com.example.data.model.FriendContact
import com.example.data.model.PhoneHashLookup
import com.example.data.model.PrivateUserInfo
import com.example.data.model.PublicProfile
import com.example.data.model.StoryItem
import com.example.data.model.ThemeMode
import com.example.data.model.UiState
import com.example.data.model.UploadProgressState
import com.example.data.model.UserNotification
import com.example.data.repository.CallAndNotificationRepository
import com.example.data.repository.FeedAndStoriesRepository
import com.example.data.repository.MessagingRepository
import com.example.data.repository.PreferencesRepository
import com.example.data.repository.ProfileAndSocialRepository
import com.example.media.MediaUploadHelper
import com.example.notifications.BivaNotificationHelper
import com.example.webrtc.NetworkHealthSnapshot
import com.example.webrtc.NetworkQualityMonitor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class BivaMainViewModel(
    val currentUserId: String,
    val authRepository: AuthRepository,
    val profileRepository: ProfileAndSocialRepository,
    val messagingRepository: MessagingRepository,
    val feedRepository: FeedAndStoriesRepository,
    val callRepository: CallAndNotificationRepository,
    val preferencesRepository: PreferencesRepository,
    val mediaUploadHelper: MediaUploadHelper,
    val networkMonitor: NetworkQualityMonitor,
    private val appContext: Context
) : ViewModel() {

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private val _uploadState = MutableStateFlow(UploadProgressState())
    val uploadState: StateFlow<UploadProgressState> = _uploadState.asStateFlow()

    private val _postLimit = MutableStateFlow(15L)
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow<List<PublicProfile>>(emptyList())
    val searchResults: StateFlow<List<PublicProfile>> = _searchResults.asStateFlow()

    private val _phoneMatches = MutableStateFlow<List<PhoneHashLookup>>(emptyList())
    val phoneMatches: StateFlow<List<PhoneHashLookup>> = _phoneMatches.asStateFlow()

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    val networkHealth: StateFlow<NetworkHealthSnapshot> = networkMonitor.health

    val myProfile: StateFlow<UiState<PublicProfile?>> = profileRepository.observePublicProfile(currentUserId)
        .asUiState("myProfile")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val myPrivateInfo: StateFlow<PrivateUserInfo?> = profileRepository.observePrivateInfo(currentUserId)
        .catch { error -> if (error is CancellationException) throw error }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val creators: StateFlow<UiState<List<PublicProfile>>> = profileRepository.observeDiscoverableCreators(40L)
        .asUiState("creators")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val friends: StateFlow<List<FriendContact>> = profileRepository.observeFriends(currentUserId)
        .catch { if (it is CancellationException) throw it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val followingIds: StateFlow<Set<String>> = profileRepository.observeFollowingIds(currentUserId)
        .catch { if (it is CancellationException) throw it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val blockedUsers: StateFlow<List<BlockedUser>> = profileRepository.observeBlockedUsers(currentUserId)
        .catch { if (it is CancellationException) throw it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val conversations: StateFlow<UiState<List<Conversation>>> = messagingRepository.observeConversations(currentUserId)
        .asUiState("conversations")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    @OptIn(ExperimentalCoroutinesApi::class)
    val feedPosts: StateFlow<UiState<List<FeedPost>>> = _postLimit
        .flatMapLatest { limit -> feedRepository.observePublicPosts(limit) }
        .asUiState("feedPosts")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val stories: StateFlow<UiState<List<StoryItem>>> = feedRepository.observeStories(25L)
        .asUiState("stories")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val callHistory: StateFlow<UiState<List<CallSession>>> = callRepository.observeCallHistory(currentUserId)
        .asUiState("callHistory")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val notifications: StateFlow<List<UserNotification>> = callRepository.observeNotifications(currentUserId)
        .catch { if (it is CancellationException) throw it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private var lastAlertedCallId: String? = null
    private var seededNotificationIds = false
    private val alertedNotificationIds = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            authRepository.ensureUserInitialized()
            _isAdmin.value = profileRepository.checkIsAdmin()
        }
        viewModelScope.launch {
            preferencesRepository.preferencesFlow.collect { prefs ->
                networkMonitor.start(prefs.lowDataMode)
            }
        }
        viewModelScope.launch {
            callHistory.collect { state ->
                if (state is UiState.Success && myPrivateInfo.value?.pushEnabled != false) {
                    val incoming = state.data.firstOrNull {
                        it.status == "ringing" && it.callerId != currentUserId
                    }
                    if (incoming != null && incoming.id != lastAlertedCallId) {
                        lastAlertedCallId = incoming.id
                        BivaNotificationHelper.showNotification(
                            appContext,
                            BivaNotificationHelper.CHANNEL_CALLS,
                            incoming.id.hashCode(),
                            if (incoming.callType == "video") "Incoming Video Call" else "Incoming Voice Call",
                            "${incoming.callerName} (@${incoming.callerBivaId})"
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            callRepository.observeNotifications(currentUserId)
                .catch { if (it is CancellationException) throw it }
                .collect { list ->
                    if (!seededNotificationIds) {
                        seededNotificationIds = true
                        list.forEach { alertedNotificationIds.add(it.id) }
                    } else if (myPrivateInfo.value?.pushEnabled != false) {
                        list.filter { !it.read && it.id !in alertedNotificationIds }.forEach { notif ->
                            alertedNotificationIds.add(notif.id)
                            val channel = when (notif.type) {
                                "message" -> BivaNotificationHelper.CHANNEL_MESSAGES
                                "call" -> BivaNotificationHelper.CHANNEL_CALLS
                                "security" -> BivaNotificationHelper.CHANNEL_SECURITY
                                else -> BivaNotificationHelper.CHANNEL_SOCIAL
                            }
                            BivaNotificationHelper.showNotification(
                                appContext,
                                channel,
                                notif.id.hashCode(),
                                notif.title.ifBlank { "Biva Connect" },
                                notif.body
                            )
                        }
                    } else {
                        list.forEach { alertedNotificationIds.add(it.id) }
                    }
                }
        }
    }

    fun emitMessage(msg: String) {
        _toastEvents.tryEmit(msg)
    }

    fun loadMorePosts() {
        _postLimit.value = (_postLimit.value + 15L).coerceAtMost(100L)
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        viewModelScope.launch {
            val res = profileRepository.searchProfiles(query)
            res.onSuccess { _searchResults.value = it }
        }
    }

    fun discoverPhoneContacts(context: Context) {
        viewModelScope.launch {
            val res = profileRepository.discoverContactsFromDevice(context)
            res.onSuccess { matches ->
                _phoneMatches.value = matches
                if (matches.isEmpty()) {
                    emitMessage("No device contacts found on Biva Connect yet.")
                }
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Unable to read contacts")
            }
        }
    }

    fun toggleFollow(target: PublicProfile, isFollowing: Boolean) {
        viewModelScope.launch {
            profileRepository.toggleFollow(target, isFollowing).onFailure {
                emitMessage(it.localizedMessage ?: "Follow action failed")
            }
        }
    }

    fun addFriend(target: PublicProfile) {
        viewModelScope.launch {
            profileRepository.addFriend(target)
                .onSuccess { emitMessage("Added ${target.displayName} to friends") }
                .onFailure { emitMessage(it.localizedMessage ?: "Unable to add friend") }
        }
    }

    fun removeFriend(friendUid: String) {
        viewModelScope.launch {
            profileRepository.removeFriend(friendUid)
                .onSuccess { emitMessage("Removed from friends") }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to remove friend") }
        }
    }

    fun blockUser(target: PublicProfile) {
        viewModelScope.launch {
            profileRepository.blockUser(target)
                .onSuccess { emitMessage("Blocked @${target.bivaId}") }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to block user") }
        }
    }

    fun unblockUser(blockedUid: String) {
        viewModelScope.launch {
            profileRepository.unblockUser(blockedUid)
                .onSuccess { emitMessage("User unblocked") }
        }
    }

    fun reportUser(targetUid: String, contentId: String = "", reason: String, details: String) {
        viewModelScope.launch {
            profileRepository.submitReport(targetUid, contentId, reason, details)
                .onSuccess { emitMessage("Report submitted to moderation team") }
                .onFailure { emitMessage(it.localizedMessage ?: "Report failed") }
        }
    }

    fun updateProfile(
        displayName: String,
        bivaId: String,
        bio: String,
        countryCode: String,
        avatarUri: Uri?,
        coverUri: Uri?,
        discoverable: Boolean,
        lowDataMode: Boolean
    ) {
        viewModelScope.launch {
            var uploadedAvatar: String? = null
            var uploadedCover: String? = null
            if (avatarUri != null) {
                _uploadState.value = UploadProgressState(true, 0.2f, "Uploading profile photo...")
                val res = mediaUploadHelper.uploadImageUri(avatarUri, "avatars", currentUserId, lowDataMode) { p ->
                    _uploadState.value = UploadProgressState(true, p, "Uploading profile photo...")
                }
                res.onSuccess { uploadedAvatar = it.downloadUrl }
                    .onFailure { emitMessage(it.localizedMessage ?: "Avatar upload failed") }
            }
            if (coverUri != null) {
                _uploadState.value = UploadProgressState(true, 0.2f, "Uploading cover photo...")
                val res = mediaUploadHelper.uploadImageUri(coverUri, "covers", currentUserId, lowDataMode) { p ->
                    _uploadState.value = UploadProgressState(true, p, "Uploading cover photo...")
                }
                res.onSuccess { uploadedCover = it.downloadUrl }
                    .onFailure { emitMessage(it.localizedMessage ?: "Cover upload failed") }
            }
            _uploadState.value = UploadProgressState()
            profileRepository.updateProfile(
                displayName = displayName,
                newBivaId = bivaId,
                bio = bio,
                countryCode = countryCode,
                avatarUrl = uploadedAvatar,
                coverUrl = uploadedCover,
                discoverable = discoverable
            ).onSuccess {
                emitMessage("Profile updated")
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Profile update failed")
            }
        }
    }

    fun publishPost(
        author: PublicProfile,
        caption: String,
        mediaType: String,
        mediaUri: Uri,
        visibility: String,
        lowDataMode: Boolean
    ) {
        viewModelScope.launch {
            _uploadState.value = UploadProgressState(true, 0.05f, "Preparing $mediaType upload...")
            val uploadRes = if (mediaType == "video") {
                mediaUploadHelper.uploadVideoUri(mediaUri, "posts", currentUserId, lowDataMode) { p ->
                    _uploadState.value = UploadProgressState(true, p, "Uploading video...")
                }
            } else {
                mediaUploadHelper.uploadImageUri(mediaUri, "posts", currentUserId, lowDataMode) { p ->
                    _uploadState.value = UploadProgressState(true, p, "Uploading photo...")
                }
            }
            _uploadState.value = UploadProgressState()
            uploadRes.onSuccess { uploaded ->
                feedRepository.createPost(
                    author = author,
                    caption = caption,
                    mediaType = mediaType,
                    mediaUrl = uploaded.downloadUrl,
                    thumbnailUrl = uploaded.thumbnailUrl,
                    visibility = visibility
                ).onSuccess {
                    emitMessage("Post published!")
                }.onFailure {
                    emitMessage(it.localizedMessage ?: "Failed to save post")
                }
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Media upload failed")
            }
        }
    }

    fun publishStory(
        author: PublicProfile,
        caption: String,
        mediaType: String,
        mediaUri: Uri?,
        backgroundHex: String,
        visibility: String,
        lowDataMode: Boolean
    ) {
        viewModelScope.launch {
            var mediaUrl = ""
            if (mediaUri != null && (mediaType == "photo" || mediaType == "video")) {
                _uploadState.value = UploadProgressState(true, 0.1f, "Uploading story...")
                val res = if (mediaType == "video") {
                    mediaUploadHelper.uploadVideoUri(mediaUri, "stories", currentUserId, lowDataMode) { p ->
                        _uploadState.value = UploadProgressState(true, p, "Uploading story...")
                    }
                } else {
                    mediaUploadHelper.uploadImageUri(mediaUri, "stories", currentUserId, lowDataMode) { p ->
                        _uploadState.value = UploadProgressState(true, p, "Uploading story...")
                    }
                }
                _uploadState.value = UploadProgressState()
                res.onSuccess { mediaUrl = it.downloadUrl }
                    .onFailure {
                        emitMessage(it.localizedMessage ?: "Story upload failed")
                        return@launch
                    }
            }
            feedRepository.publishStory(
                author = author,
                caption = caption,
                mediaType = if (mediaUrl.isBlank()) "text" else mediaType,
                mediaUrl = mediaUrl,
                backgroundHex = backgroundHex,
                visibility = visibility
            ).onSuccess {
                emitMessage("Story shared!")
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Story failed")
            }
        }
    }

    fun sendMediaChatMessage(
        conversationId: String,
        participantUids: List<String>,
        senderName: String,
        type: String,
        uri: Uri?,
        audioFile: File? = null,
        durationSec: Long = 0L,
        lowDataMode: Boolean,
        replyToId: String = "",
        replyPreview: String = ""
    ) {
        viewModelScope.launch {
            _uploadState.value = UploadProgressState(true, 0.1f, "Sending $type...")
            val uploadRes = when {
                audioFile != null -> mediaUploadHelper.uploadAudioFile(audioFile, currentUserId) { p ->
                    _uploadState.value = UploadProgressState(true, p, "Uploading voice note...")
                }
                uri != null && type == "video" -> mediaUploadHelper.uploadVideoUri(uri, "chat_media", currentUserId, lowDataMode) { p ->
                    _uploadState.value = UploadProgressState(true, p, "Uploading video...")
                }
                uri != null -> mediaUploadHelper.uploadImageUri(uri, "chat_media", currentUserId, lowDataMode) { p ->
                    _uploadState.value = UploadProgressState(true, p, "Uploading photo...")
                }
                else -> Result.failure(IllegalArgumentException("No media selected"))
            }
            _uploadState.value = UploadProgressState()
            uploadRes.onSuccess { uploaded ->
                messagingRepository.sendMessage(
                    conversationId = conversationId,
                    participantUids = participantUids,
                    senderName = senderName,
                    text = "",
                    type = type,
                    mediaUrl = uploaded.downloadUrl,
                    mediaThumbUrl = uploaded.thumbnailUrl,
                    replyToId = replyToId,
                    replyPreview = replyPreview,
                    durationSec = durationSec
                ).onFailure {
                    emitMessage(it.localizedMessage ?: "Message failed")
                }
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Media upload failed")
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
            profileRepository.updatePrivatePreferences(themeMode = mode.wireValue)
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferencesRepository.setLanguage(language)
            profileRepository.updatePrivatePreferences(language = language.code)
        }
    }

    fun setLowDataMode(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setLowDataMode(enabled)
            networkMonitor.setLowDataMode(enabled)
            profileRepository.updatePrivatePreferences(lowDataMode = enabled)
        }
    }

    fun setReadReceipts(enabled: Boolean) {
        viewModelScope.launch {
            profileRepository.updatePrivatePreferences(readReceiptsEnabled = enabled)
        }
    }

    fun setPushEnabled(enabled: Boolean) {
        viewModelScope.launch {
            profileRepository.updatePrivatePreferences(pushEnabled = enabled)
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            callRepository.markNotificationRead(currentUserId, notificationId)
        }
    }

    override fun onCleared() {
        super.onCleared()
        networkMonitor.stop()
    }

    private fun <T> Flow<T>.asUiState(label: String): Flow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w("BivaMainVM", "Error observing $label", error)
                emit(UiState.Error(error.message ?: "Failed to observe $label"))
            }
}
