package com.example.data.repository

import com.example.data.appwrite.AppwriteClient
import com.example.data.appwrite.AppwriteJsonMapper
import com.example.data.appwrite.AppwriteQuery
import com.example.data.model.CallQualityMode
import com.example.data.model.CallSession
import com.example.data.model.IceCandidateModel
import com.example.data.model.PublicProfile
import com.example.data.model.UserNotification
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

class CallAndNotificationRepository(
    private val appwrite: AppwriteClient
) {
    private fun participantPermissions(participantUids: List<String>): List<String> =
        participantUids.distinct().flatMap { uid ->
            listOf("read(\"user:$uid\")", "update(\"user:$uid\")")
        }

    fun observeCallHistory(userId: String): Flow<List<CallSession>> =
        appwrite.observeCollection("call_sessions", pollIntervalMs = 3_000L) {
            appwrite.requireUserId()
            val res = appwrite.listDocuments(
                "call_sessions",
                listOf(
                    AppwriteQuery.contains("participant_uids", userId),
                    AppwriteQuery.orderDesc("\$createdAt"),
                    AppwriteQuery.limit(30)
                )
            )
            AppwriteJsonMapper.mapDocuments(res, AppwriteJsonMapper::toCallSession)
        }

    fun observeCallSession(callId: String): Flow<CallSession?> =
        appwrite.observeCollection("call_sessions", pollIntervalMs = 1_500L) {
            appwrite.getDocumentOrNull("call_sessions", callId)?.let(AppwriteJsonMapper::toCallSession)
        }

    fun observeIceCandidates(callId: String, userId: String): Flow<List<IceCandidateModel>> =
        appwrite.observeCollection("call_candidates", pollIntervalMs = 1_500L) {
            val res = appwrite.listDocuments(
                "call_candidates",
                listOf(
                    AppwriteQuery.equal("call_id", callId),
                    AppwriteQuery.contains("participant_uids", userId),
                    AppwriteQuery.orderAsc("\$createdAt"),
                    AppwriteQuery.limit(100)
                )
            )
            AppwriteJsonMapper.mapDocuments(res, AppwriteJsonMapper::toIceCandidate)
        }

    fun observeNotifications(userId: String): Flow<List<UserNotification>> =
        appwrite.observeCollection("notifications", pollIntervalMs = 6_000L) {
            appwrite.requireUserId()
            val res = appwrite.listDocuments(
                "notifications",
                listOf(
                    AppwriteQuery.equal("recipient_id", userId),
                    AppwriteQuery.orderDesc("\$createdAt"),
                    AppwriteQuery.limit(40)
                )
            )
            AppwriteJsonMapper.mapDocuments(res, AppwriteJsonMapper::toNotification)
        }

    suspend fun createOutgoingCall(
        caller: PublicProfile,
        participantUids: List<String>,
        callType: String,
        qualityMode: CallQualityMode
    ): Result<String> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        val participants = (participantUids + uid).distinct().take(16)
        require(participants.size >= 2) { "At least two participants required for a call" }
        return try {
            val created = appwrite.createDocument(
                collectionId = "call_sessions",
                data = JSONObject()
                    .put("caller_id", uid)
                    .put("caller_name", caller.displayName.take(60).ifBlank { "Biva User" })
                    .put("caller_biva_id", caller.bivaId.take(24))
                    .put("participant_uids", JSONArray(participants))
                    .put("call_type", callType)
                    .put("status", "ringing")
                    .put("offer_sdp", "")
                    .put("answer_sdp", "")
                    .put("quality_mode", qualityMode.wireValue)
                    .put("duration_sec", 0L),
                permissions = participantPermissions(participants)
            )
            val callId = created.optString("\$id")
            if (callId.isBlank()) {
                return Result.failure(IllegalStateException("Failed to create call session"))
            }

            for (targetUid in participants) {
                if (targetUid != uid) {
                    runCatching {
                        appwrite.createDocument(
                            collectionId = "notifications",
                            data = JSONObject()
                                .put("recipient_id", targetUid)
                                .put("sender_id", uid)
                                .put("sender_name", caller.displayName.take(60).ifBlank { "Biva User" })
                                .put("type", "call")
                                .put("title", if (callType == "video") "Incoming Video Call" else "Incoming Voice Call")
                                .put("body", "${caller.displayName} (@${caller.bivaId}) is calling you")
                                .put("reference_id", callId)
                                .put("read", false),
                            permissions = listOf(
                                "read(\"user:$targetUid\")",
                                "read(\"user:$uid\")",
                                "update(\"user:$targetUid\")",
                                "delete(\"user:$targetUid\")"
                            )
                        )
                    }
                }
            }
            Result.success(callId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateCallSdpAndStatus(
        callId: String,
        status: String? = null,
        offerSdp: String? = null,
        answerSdp: String? = null,
        qualityMode: CallQualityMode? = null,
        durationSec: Long? = null
    ): Result<Unit> = try {
        appwrite.requireUserId()
        val updates = JSONObject()
        if (status != null) updates.put("status", status)
        if (offerSdp != null) updates.put("offer_sdp", offerSdp.take(30000))
        if (answerSdp != null) updates.put("answer_sdp", answerSdp.take(30000))
        if (qualityMode != null) updates.put("quality_mode", qualityMode.wireValue)
        if (durationSec != null) updates.put("duration_sec", durationSec)
        if (updates.length() > 0) {
            appwrite.updateDocument("call_sessions", callId, updates)
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun addIceCandidate(
        callId: String,
        participantUids: List<String>,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String
    ): Result<Unit> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            appwrite.createDocument(
                collectionId = "call_candidates",
                data = JSONObject()
                    .put("call_id", callId)
                    .put("sender_id", uid)
                    .put("participant_uids", JSONArray(participantUids))
                    .put("sdp_mid", sdpMid.take(64))
                    .put("sdp_m_line_index", sdpMLineIndex.toLong())
                    .put("candidate", candidate.take(2048)),
                permissions = participantPermissions(participantUids)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(userId: String, notificationId: String) {
        runCatching {
            val doc = appwrite.getDocumentOrNull("notifications", notificationId) ?: return@runCatching
            if (doc.optString("recipient_id") == userId) {
                appwrite.updateDocument(
                    "notifications",
                    notificationId,
                    JSONObject().put("read", true)
                )
            }
        }
    }
}
