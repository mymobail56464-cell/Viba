package com.example.data.repository

import com.example.data.appwrite.AppwriteClient
import com.example.data.appwrite.AppwriteJsonMapper
import com.example.data.appwrite.AppwriteQuery
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.localization.InternationalSupport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class MessagingRepository(
    private val appwrite: AppwriteClient
) {
    private fun participantPermissions(participantUids: List<String>): List<String> =
        participantUids.distinct().flatMap { uid ->
            listOf("read(\"user:$uid\")", "update(\"user:$uid\")")
        }

    fun observeConversations(userId: String): Flow<List<Conversation>> =
        appwrite.observeCollection("conversations", pollIntervalMs = 4_000L) {
            appwrite.requireUserId()
            val res = appwrite.listDocuments(
                "conversations",
                listOf(
                    AppwriteQuery.contains("participant_uids", userId),
                    AppwriteQuery.orderDesc("\$updatedAt"),
                    AppwriteQuery.limit(50)
                )
            )
            AppwriteJsonMapper.mapDocuments(res, AppwriteJsonMapper::toConversation)
                .sortedByDescending { it.lastMessageAt ?: it.updatedAt ?: 0L }
        }

    fun observeConversation(conversationId: String): Flow<Conversation?> =
        appwrite.observeCollection("conversations", pollIntervalMs = 3_000L) {
            appwrite.getDocumentOrNull("conversations", conversationId)?.let(AppwriteJsonMapper::toConversation)
        }

    fun observeMessages(conversationId: String, currentUserId: String): Flow<List<ChatMessage>> =
        appwrite.observeCollection("messages", pollIntervalMs = 2_500L) {
            appwrite.requireUserId()
            val res = appwrite.listDocuments(
                "messages",
                listOf(
                    AppwriteQuery.equal("conversation_id", conversationId),
                    AppwriteQuery.contains("participant_uids", currentUserId),
                    AppwriteQuery.orderAsc("\$createdAt"),
                    AppwriteQuery.limit(200)
                )
            )
            AppwriteJsonMapper.mapDocuments(res, AppwriteJsonMapper::toChatMessage)
                .sortedBy { it.createdAt ?: 0L }
        }

    suspend fun getOrCreateDirectConversation(targetUid: String): Result<String> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        val sortedPair = listOf(uid, targetUid).sorted()
        val deterministicId = "dm_${InternationalSupport.sha256Hex("${sortedPair[0]}_${sortedPair[1]}").take(30)}"
        return try {
            val existing = appwrite.getDocumentOrNull("conversations", deterministicId)
            if (existing == null) {
                appwrite.createDocument(
                    collectionId = "conversations",
                    documentId = deterministicId,
                    data = JSONObject()
                        .put("title", "")
                        .put("type", "direct")
                        .put("participant_uids", JSONArray(sortedPair))
                        .put("created_by", uid)
                        .put("last_message_text", "")
                        .put("last_sender_id", uid)
                        .put("typing_uids", JSONArray())
                        .put("last_message_at", java.time.Instant.now().toString()),
                    permissions = participantPermissions(sortedPair)
                )
            }
            Result.success(deterministicId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createGroupConversation(title: String, participantUids: List<String>): Result<String> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        val allParticipants = (participantUids + uid).distinct().take(50)
        require(allParticipants.size >= 2) { "Group requires at least 2 participants" }
        val convId = "grp_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        return try {
            appwrite.createDocument(
                collectionId = "conversations",
                documentId = convId,
                data = JSONObject()
                    .put("title", title.trim().ifBlank { "Biva Group" }.take(80))
                    .put("type", "group")
                    .put("participant_uids", JSONArray(allParticipants))
                    .put("created_by", uid)
                    .put("last_message_text", "Group created")
                    .put("last_sender_id", uid)
                    .put("typing_uids", JSONArray())
                    .put("last_message_at", java.time.Instant.now().toString()),
                permissions = participantPermissions(allParticipants)
            )
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        conversationId: String,
        participantUids: List<String>,
        senderName: String,
        text: String,
        type: String = "text",
        mediaUrl: String = "",
        mediaThumbUrl: String = "",
        replyToId: String = "",
        replyPreview: String = "",
        durationSec: Long = 0L
    ): Result<Unit> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val cleanText = text.trim().take(4000)
            val preview = when (type) {
                "image" -> "📷 Photo"
                "video" -> "🎥 Video"
                "voice" -> "🎤 Voice message (${durationSec}s)"
                else -> cleanText.take(120)
            }
            val safeSenderName = senderName.take(60).ifBlank { "Biva User" }
            val msgPayload = JSONObject()
                .put("conversation_id", conversationId)
                .put("sender_id", uid)
                .put("sender_name", safeSenderName)
                .put("participant_uids", JSONArray(participantUids))
                .put("text", cleanText)
                .put("type", type)
                .put("media_url", mediaUrl.take(1500))
                .put("media_thumb_url", mediaThumbUrl.take(1500))
                .put("reply_to_id", replyToId.take(128))
                .put("reply_preview", replyPreview.take(200))
                .put("read_by_uids", JSONArray(listOf(uid)))
                .put("delivered_to_uids", JSONArray(listOf(uid)))
                .put("deleted", false)
                .put("duration_sec", durationSec)

            val perms = participantPermissions(participantUids) + "delete(\"user:$uid\")"
            appwrite.createDocument(
                collectionId = "messages",
                data = msgPayload,
                permissions = perms
            )
            appwrite.updateDocument(
                "conversations",
                conversationId,
                JSONObject()
                    .put("last_message_text", preview)
                    .put("last_sender_id", uid)
                    .put("last_message_at", java.time.Instant.now().toString())
            )

            for (recipientUid in participantUids) {
                if (recipientUid != uid) {
                    runCatching {
                        appwrite.createDocument(
                            collectionId = "notifications",
                            data = JSONObject()
                                .put("recipient_id", recipientUid)
                                .put("sender_id", uid)
                                .put("sender_name", safeSenderName)
                                .put("type", "message")
                                .put("title", senderName.take(60).ifBlank { "New Message" })
                                .put("body", preview.ifBlank { "New message" })
                                .put("reference_id", conversationId)
                                .put("read", false),
                            permissions = listOf(
                                "read(\"user:$recipientUid\")",
                                "read(\"user:$uid\")",
                                "update(\"user:$recipientUid\")",
                                "delete(\"user:$recipientUid\")"
                            )
                        )
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setTypingIndicator(conversationId: String, isTyping: Boolean): Result<Unit> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val doc = appwrite.getDocumentOrNull("conversations", conversationId)
                ?: return Result.success(Unit)
            val current = AppwriteJsonMapper.toConversation(doc).typingUids
            val updated = if (isTyping) (current + uid).distinct() else current.filter { it != uid }
            appwrite.updateDocument(
                "conversations",
                conversationId,
                JSONObject().put("typing_uids", JSONArray(updated))
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markMessagesDeliveredAndRead(
        conversationId: String,
        messages: List<ChatMessage>,
        sendReadReceipt: Boolean
    ) {
        val uid = appwrite.currentUserId() ?: return
        for (msg in messages) {
            if (msg.senderId != uid && msg.id.isNotBlank()) {
                val needsDelivered = uid !in msg.deliveredToUids
                val needsRead = sendReadReceipt && uid !in msg.readByUids
                if (needsDelivered || needsRead) {
                    val patch = JSONObject()
                    if (needsDelivered) {
                        patch.put("delivered_to_uids", JSONArray((msg.deliveredToUids + uid).distinct()))
                    }
                    if (needsRead) {
                        patch.put("read_by_uids", JSONArray((msg.readByUids + uid).distinct()))
                    }
                    runCatching {
                        appwrite.updateDocument("messages", msg.id, patch)
                    }
                }
            }
        }
    }

    suspend fun deleteOwnMessage(conversationId: String, messageId: String): Result<Unit> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val existing = appwrite.getDocumentOrNull("messages", messageId)
                ?: return Result.failure(IllegalStateException("Message not found"))
            if (existing.optString("sender_id") != uid) {
                return Result.failure(IllegalStateException("You can only delete your own messages"))
            }
            appwrite.updateDocument(
                "messages",
                messageId,
                JSONObject()
                    .put("text", "Message deleted")
                    .put("deleted", true)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
