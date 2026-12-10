package com.example.data.appwrite

import com.example.data.model.AbuseReport
import com.example.data.model.BlockedUser
import com.example.data.model.CallSession
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.FeedPost
import com.example.data.model.FriendContact
import com.example.data.model.IceCandidateModel
import com.example.data.model.PhoneHashLookup
import com.example.data.model.PostComment
import com.example.data.model.PrivateUserInfo
import com.example.data.model.PublicProfile
import com.example.data.model.StoryItem
import com.example.data.model.UserNotification
import com.example.localization.InternationalSupport
import org.json.JSONArray
import org.json.JSONObject

object AppwriteJsonMapper {

    private fun JSONObject.str(key: String, fallback: String = ""): String =
        if (isNull(key)) fallback else optString(key, fallback)

    private fun JSONObject.strList(key: String): List<String> {
        val arr = optJSONArray(key) ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val v = arr.optString(i)
                if (v.isNotBlank()) add(v)
            }
        }
    }

    private fun JSONObject.ts(key: String): Long? =
        InternationalSupport.parseIsoTimestampMillis(str(key))

    private fun JSONObject.docCreatedAt(): Long? =
        ts("\$createdAt") ?: ts("created_at")

    private fun JSONObject.docUpdatedAt(): Long? =
        ts("\$updatedAt") ?: ts("updated_at")

    fun <T> mapDocuments(listResponse: JSONObject, mapper: (JSONObject) -> T): List<T> {
        val arr: JSONArray = listResponse.optJSONArray("documents") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(mapper(obj))
            }
        }
    }

    fun toPublicProfile(obj: JSONObject): PublicProfile {
        val uid = obj.str("user_id").ifBlank { obj.str("\$id") }
        return PublicProfile(
            id = uid,
            userId = uid,
            displayName = obj.str("display_name"),
            bivaId = obj.str("biva_id"),
            bio = obj.str("bio"),
            avatarUrl = obj.str("avatar_url"),
            coverUrl = obj.str("cover_url"),
            countryCode = obj.str("country_code", "BD"),
            discoverable = obj.optBoolean("discoverable", true),
            founder = obj.optBoolean("founder", false),
            verified = obj.optBoolean("verified", false),
            role = obj.str("role", "user"),
            creatorAttribution = obj.str("creator_attribution"),
            presenceStatus = obj.str("presence_status", "online"),
            followersCount = obj.optLong("followers_count", 0L),
            followingCount = obj.optLong("following_count", 0L),
            lastActiveAt = obj.ts("last_active_at") ?: obj.docUpdatedAt(),
            createdAt = obj.docCreatedAt(),
            updatedAt = obj.docUpdatedAt()
        )
    }

    fun toPrivateUserInfo(obj: JSONObject): PrivateUserInfo {
        val uid = obj.str("user_id").ifBlank { obj.str("\$id") }
        return PrivateUserInfo(
            id = uid,
            userId = uid,
            email = obj.str("email"),
            primaryPhone = obj.str("primary_phone"),
            linkedPhones = obj.strList("linked_phones"),
            readReceiptsEnabled = obj.optBoolean("read_receipts_enabled", true),
            lowDataMode = obj.optBoolean("low_data_mode", false),
            language = obj.str("language", "en"),
            themeMode = obj.str("theme_mode", "system"),
            pushEnabled = obj.optBoolean("push_enabled", true),
            fcmToken = obj.str("fcm_token"),
            createdAt = obj.docCreatedAt(),
            updatedAt = obj.docUpdatedAt()
        )
    }

    fun toPhoneHashLookup(obj: JSONObject): PhoneHashLookup = PhoneHashLookup(
        id = obj.str("phone_hash").ifBlank { obj.str("\$id") },
        userId = obj.str("user_id"),
        bivaId = obj.str("biva_id"),
        displayName = obj.str("display_name"),
        discoverableByPhone = obj.optBoolean("discoverable_by_phone", true),
        createdAt = obj.docCreatedAt(),
        updatedAt = obj.docUpdatedAt()
    )

    fun toFriendContact(obj: JSONObject): FriendContact = FriendContact(
        id = obj.str("\$id").ifBlank { obj.str("friend_uid") },
        friendUid = obj.str("friend_uid"),
        displayName = obj.str("display_name"),
        bivaId = obj.str("biva_id"),
        avatarUrl = obj.str("avatar_url"),
        createdAt = obj.docCreatedAt()
    )

    fun toBlockedUser(obj: JSONObject): BlockedUser = BlockedUser(
        id = obj.str("\$id").ifBlank { obj.str("blocked_uid") },
        blockedUid = obj.str("blocked_uid"),
        bivaId = obj.str("biva_id"),
        displayName = obj.str("display_name"),
        createdAt = obj.docCreatedAt()
    )

    fun toNotification(obj: JSONObject): UserNotification = UserNotification(
        id = obj.str("\$id"),
        senderId = obj.str("sender_id"),
        senderName = obj.str("sender_name"),
        type = obj.str("type", "message"),
        title = obj.str("title"),
        body = obj.str("body"),
        referenceId = obj.str("reference_id"),
        read = obj.optBoolean("read", false),
        createdAt = obj.docCreatedAt()
    )

    fun toConversation(obj: JSONObject): Conversation = Conversation(
        id = obj.str("\$id"),
        title = obj.str("title"),
        type = obj.str("type", "direct"),
        participantUids = obj.strList("participant_uids"),
        createdBy = obj.str("created_by"),
        lastMessageText = obj.str("last_message_text"),
        lastSenderId = obj.str("last_sender_id"),
        typingUids = obj.strList("typing_uids"),
        lastMessageAt = obj.ts("last_message_at") ?: obj.docUpdatedAt(),
        createdAt = obj.docCreatedAt(),
        updatedAt = obj.docUpdatedAt()
    )

    fun toChatMessage(obj: JSONObject): ChatMessage = ChatMessage(
        id = obj.str("\$id"),
        senderId = obj.str("sender_id"),
        senderName = obj.str("sender_name"),
        participantUids = obj.strList("participant_uids"),
        text = obj.str("text"),
        type = obj.str("type", "text"),
        mediaUrl = obj.str("media_url"),
        mediaThumbUrl = obj.str("media_thumb_url"),
        replyToId = obj.str("reply_to_id"),
        replyPreview = obj.str("reply_preview"),
        readByUids = obj.strList("read_by_uids"),
        deliveredToUids = obj.strList("delivered_to_uids"),
        deleted = obj.optBoolean("deleted", false),
        durationSec = obj.optLong("duration_sec", 0L),
        createdAt = obj.docCreatedAt(),
        updatedAt = obj.docUpdatedAt()
    )

    fun toFeedPost(obj: JSONObject): FeedPost = FeedPost(
        id = obj.str("\$id"),
        authorId = obj.str("author_id"),
        authorName = obj.str("author_name"),
        authorBivaId = obj.str("author_biva_id"),
        authorVerified = obj.optBoolean("author_verified", false),
        authorFounder = obj.optBoolean("author_founder", false),
        caption = obj.str("caption"),
        mediaType = obj.str("media_type", "photo"),
        mediaUrl = obj.str("media_url"),
        thumbnailUrl = obj.str("thumbnail_url"),
        visibility = obj.str("visibility", "public"),
        likesCount = obj.optLong("likes_count", 0L),
        commentsCount = obj.optLong("comments_count", 0L),
        createdAt = obj.docCreatedAt(),
        updatedAt = obj.docUpdatedAt()
    )

    fun toPostComment(obj: JSONObject): PostComment = PostComment(
        id = obj.str("\$id"),
        authorId = obj.str("author_id"),
        authorName = obj.str("author_name"),
        authorBivaId = obj.str("author_biva_id"),
        text = obj.str("text"),
        postVisibility = obj.str("post_visibility", "public"),
        createdAt = obj.docCreatedAt()
    )

    fun toStoryItem(obj: JSONObject): StoryItem = StoryItem(
        id = obj.str("\$id"),
        authorId = obj.str("author_id"),
        authorName = obj.str("author_name"),
        authorBivaId = obj.str("author_biva_id"),
        authorVerified = obj.optBoolean("author_verified", false),
        authorFounder = obj.optBoolean("author_founder", false),
        caption = obj.str("caption"),
        mediaType = obj.str("media_type", "text"),
        mediaUrl = obj.str("media_url"),
        backgroundHex = obj.str("background_hex", "#162466"),
        visibility = obj.str("visibility", "public"),
        reactionsCount = obj.optLong("reactions_count", 0L),
        createdAt = obj.docCreatedAt()
    )

    fun toCallSession(obj: JSONObject): CallSession = CallSession(
        id = obj.str("\$id"),
        callerId = obj.str("caller_id"),
        callerName = obj.str("caller_name"),
        callerBivaId = obj.str("caller_biva_id"),
        participantUids = obj.strList("participant_uids"),
        callType = obj.str("call_type", "voice"),
        status = obj.str("status", "ringing"),
        offerSdp = obj.str("offer_sdp"),
        answerSdp = obj.str("answer_sdp"),
        qualityMode = obj.str("quality_mode", "hd"),
        durationSec = obj.optLong("duration_sec", 0L),
        createdAt = obj.docCreatedAt(),
        updatedAt = obj.docUpdatedAt()
    )

    fun toIceCandidate(obj: JSONObject): IceCandidateModel = IceCandidateModel(
        id = obj.str("\$id"),
        senderId = obj.str("sender_id"),
        participantUids = obj.strList("participant_uids"),
        sdpMid = obj.str("sdp_mid"),
        sdpMLineIndex = obj.optLong("sdp_m_line_index", 0L),
        candidate = obj.str("candidate"),
        createdAt = obj.docCreatedAt()
    )

    fun toAbuseReport(obj: JSONObject): AbuseReport = AbuseReport(
        id = obj.str("\$id"),
        reporterId = obj.str("reporter_id"),
        targetUserId = obj.str("target_user_id"),
        targetContentId = obj.str("target_content_id"),
        reason = obj.str("reason"),
        details = obj.str("details"),
        status = obj.str("status", "open"),
        createdAt = obj.docCreatedAt(),
        updatedAt = obj.docUpdatedAt()
    )
}
