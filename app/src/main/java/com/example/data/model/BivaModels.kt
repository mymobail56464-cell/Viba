package com.example.data.model

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class ThemeMode(val wireValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromWire(value: String?): ThemeMode =
            entries.firstOrNull { it.wireValue == value } ?: SYSTEM
    }
}

enum class AppLanguage(val code: String, val nativeName: String) {
    ENGLISH("en", "English"),
    BENGALI("bn", "বাংলা");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}

enum class CallQualityMode(val wireValue: String) {
    HD("hd"),
    BALANCED("balanced"),
    LOW_DATA("low_data"),
    AUDIO_ONLY("audio_only");

    companion object {
        fun fromWire(value: String?): CallQualityMode =
            entries.firstOrNull { it.wireValue == value } ?: HD
    }
}

data class PublicProfile(
    val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val bivaId: String = "",
    val bio: String = "",
    val avatarUrl: String = "",
    val coverUrl: String = "",
    val countryCode: String = "BD",
    val discoverable: Boolean = true,
    val founder: Boolean = false,
    val verified: Boolean = false,
    val role: String = "user",
    val creatorAttribution: String = "",
    val presenceStatus: String = "online",
    val followersCount: Long = 0L,
    val followingCount: Long = 0L,
    val lastActiveAt: Long? = null,
    val createdAt: Long? = null,
    val updatedAt: Long? = null
)

data class PrivateUserInfo(
    val id: String = "",
    val userId: String = "",
    val email: String = "",
    val primaryPhone: String = "",
    val linkedPhones: List<String> = emptyList(),
    val readReceiptsEnabled: Boolean = true,
    val lowDataMode: Boolean = false,
    val language: String = "en",
    val themeMode: String = "system",
    val pushEnabled: Boolean = true,
    val fcmToken: String = "",
    val createdAt: Long? = null,
    val updatedAt: Long? = null
)

data class PhoneHashLookup(
    val id: String = "",
    val userId: String = "",
    val bivaId: String = "",
    val displayName: String = "",
    val discoverableByPhone: Boolean = true,
    val createdAt: Long? = null,
    val updatedAt: Long? = null
)

data class FollowEdge(
    val id: String = "",
    val followerUid: String = "",
    val targetUid: String = "",
    val followerName: String = "",
    val followerBivaId: String = "",
    val createdAt: Long? = null
)

data class FriendContact(
    val id: String = "",
    val friendUid: String = "",
    val displayName: String = "",
    val bivaId: String = "",
    val avatarUrl: String = "",
    val createdAt: Long? = null
)

data class BlockedUser(
    val id: String = "",
    val blockedUid: String = "",
    val bivaId: String = "",
    val displayName: String = "",
    val createdAt: Long? = null
)

data class UserNotification(
    val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val type: String = "message",
    val title: String = "",
    val body: String = "",
    val referenceId: String = "",
    val read: Boolean = false,
    val createdAt: Long? = null
)

data class Conversation(
    val id: String = "",
    val title: String = "",
    val type: String = "direct",
    val participantUids: List<String> = emptyList(),
    val createdBy: String = "",
    val lastMessageText: String = "",
    val lastSenderId: String = "",
    val typingUids: List<String> = emptyList(),
    val lastMessageAt: Long? = null,
    val createdAt: Long? = null,
    val updatedAt: Long? = null
)

data class ChatMessage(
    val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val participantUids: List<String> = emptyList(),
    val text: String = "",
    val type: String = "text",
    val mediaUrl: String = "",
    val mediaThumbUrl: String = "",
    val replyToId: String = "",
    val replyPreview: String = "",
    val readByUids: List<String> = emptyList(),
    val deliveredToUids: List<String> = emptyList(),
    val deleted: Boolean = false,
    val durationSec: Long = 0L,
    val createdAt: Long? = null,
    val updatedAt: Long? = null
)

data class FeedPost(
    val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorBivaId: String = "",
    val authorVerified: Boolean = false,
    val authorFounder: Boolean = false,
    val caption: String = "",
    val mediaType: String = "photo",
    val mediaUrl: String = "",
    val thumbnailUrl: String = "",
    val visibility: String = "public",
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    val createdAt: Long? = null,
    val updatedAt: Long? = null
)

data class PostComment(
    val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorBivaId: String = "",
    val text: String = "",
    val postVisibility: String = "public",
    val createdAt: Long? = null
)

data class StoryItem(
    val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorBivaId: String = "",
    val authorVerified: Boolean = false,
    val authorFounder: Boolean = false,
    val caption: String = "",
    val mediaType: String = "text",
    val mediaUrl: String = "",
    val backgroundHex: String = "#162466",
    val visibility: String = "public",
    val reactionsCount: Long = 0L,
    val createdAt: Long? = null
)

data class CallSession(
    val id: String = "",
    val callerId: String = "",
    val callerName: String = "",
    val callerBivaId: String = "",
    val participantUids: List<String> = emptyList(),
    val callType: String = "voice",
    val status: String = "ringing",
    val offerSdp: String = "",
    val answerSdp: String = "",
    val qualityMode: String = "hd",
    val durationSec: Long = 0L,
    val createdAt: Long? = null,
    val updatedAt: Long? = null
)

data class IceCandidateModel(
    val id: String = "",
    val senderId: String = "",
    val participantUids: List<String> = emptyList(),
    val sdpMid: String = "",
    val sdpMLineIndex: Long = 0L,
    val candidate: String = "",
    val createdAt: Long? = null
)

data class AbuseReport(
    val id: String = "",
    val reporterId: String = "",
    val targetUserId: String = "",
    val targetContentId: String = "",
    val reason: String = "",
    val details: String = "",
    val status: String = "open",
    val createdAt: Long? = null,
    val updatedAt: Long? = null
)

data class UploadProgressState(
    val active: Boolean = false,
    val progressFraction: Float = 0f,
    val statusLabel: String = ""
)
