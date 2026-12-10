package com.example.data.repository

import android.content.Context
import android.provider.ContactsContract
import com.example.data.appwrite.AppwriteClient
import com.example.data.appwrite.AppwriteJsonMapper
import com.example.data.appwrite.AppwriteQuery
import com.example.data.model.AbuseReport
import com.example.data.model.BlockedUser
import com.example.data.model.FriendContact
import com.example.data.model.PhoneHashLookup
import com.example.data.model.PrivateUserInfo
import com.example.data.model.PublicProfile
import com.example.localization.InternationalSupport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONObject

class ProfileAndSocialRepository(
    private val appwrite: AppwriteClient
) {
    fun observePublicProfile(userId: String): Flow<PublicProfile?> =
        appwrite.observeCollection("profiles", "follow_edges", pollIntervalMs = 8_000L) {
            val doc = appwrite.getDocumentOrNull("profiles", userId) ?: return@observeCollection null
            val base = AppwriteJsonMapper.toPublicProfile(doc)
            val followersTotal = runCatching {
                appwrite.listDocuments(
                    "follow_edges",
                    listOf(AppwriteQuery.equal("target_uid", userId), AppwriteQuery.limit(1))
                ).optLong("total", base.followersCount)
            }.getOrDefault(base.followersCount)
            val followingTotal = runCatching {
                appwrite.listDocuments(
                    "follow_edges",
                    listOf(AppwriteQuery.equal("follower_uid", userId), AppwriteQuery.limit(1))
                ).optLong("total", base.followingCount)
            }.getOrDefault(base.followingCount)
            base.copy(followersCount = followersTotal, followingCount = followingTotal)
        }

    fun observePrivateInfo(userId: String): Flow<PrivateUserInfo?> =
        appwrite.observeCollection("private_user_info", pollIntervalMs = 8_000L) {
            appwrite.getDocumentOrNull("private_user_info", userId)?.let(AppwriteJsonMapper::toPrivateUserInfo)
        }

    fun observeDiscoverableCreators(limitCount: Long = 30L): Flow<List<PublicProfile>> =
        appwrite.observeCollection("profiles", pollIntervalMs = 12_000L) {
            appwrite.requireUserId()
            val res = appwrite.listDocuments(
                "profiles",
                listOf(AppwriteQuery.equal("discoverable", true), AppwriteQuery.limit(limitCount))
            )
            AppwriteJsonMapper.mapDocuments(res, AppwriteJsonMapper::toPublicProfile)
                .sortedWith(
                    compareByDescending<PublicProfile> { it.founder }
                        .thenByDescending { it.verified }
                        .thenByDescending { it.lastActiveAt ?: 0L }
                )
        }

    fun observeFriends(userId: String): Flow<List<FriendContact>> =
        appwrite.observeCollection("friend_contacts", pollIntervalMs = 10_000L) {
            val res = appwrite.listDocuments(
                "friend_contacts",
                listOf(AppwriteQuery.equal("owner_uid", userId), AppwriteQuery.limit(100))
            )
            AppwriteJsonMapper.mapDocuments(res, AppwriteJsonMapper::toFriendContact)
                .sortedBy { it.displayName.lowercase() }
        }

    fun observeFollowingIds(userId: String): Flow<Set<String>> =
        appwrite.observeCollection("follow_edges", pollIntervalMs = 10_000L) {
            val res = appwrite.listDocuments(
                "follow_edges",
                listOf(AppwriteQuery.equal("follower_uid", userId), AppwriteQuery.limit(200))
            )
            val docs = res.optJSONArray("documents") ?: return@observeCollection emptySet()
            buildSet {
                for (i in 0 until docs.length()) {
                    val target = docs.optJSONObject(i)?.optString("target_uid").orEmpty()
                    if (target.isNotBlank()) add(target)
                }
            }
        }

    fun observeBlockedUsers(userId: String): Flow<List<BlockedUser>> =
        appwrite.observeCollection("blocked_users", pollIntervalMs = 12_000L) {
            val res = appwrite.listDocuments(
                "blocked_users",
                listOf(AppwriteQuery.equal("owner_uid", userId), AppwriteQuery.limit(100))
            )
            AppwriteJsonMapper.mapDocuments(res, AppwriteJsonMapper::toBlockedUser)
        }

    suspend fun searchProfiles(queryText: String): Result<List<PublicProfile>> {
        val cleaned = queryText.trim().removePrefix("@").lowercase()
        return try {
            appwrite.requireUserId()
            val res = appwrite.listDocuments(
                "profiles",
                listOf(AppwriteQuery.equal("discoverable", true), AppwriteQuery.limit(50))
            )
            val all = AppwriteJsonMapper.mapDocuments(res, AppwriteJsonMapper::toPublicProfile)
            val filtered = if (cleaned.isEmpty()) {
                all
            } else {
                all.filter {
                    it.bivaId.lowercase().contains(cleaned) ||
                        it.displayName.lowercase().contains(cleaned)
                }
            }
            Result.success(filtered)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun findFounderProfile(): PublicProfile? = try {
        val res = appwrite.listDocuments(
            "profiles",
            listOf(
                AppwriteQuery.equal("discoverable", true),
                AppwriteQuery.equal("biva_id", "robinbro69"),
                AppwriteQuery.limit(1)
            )
        )
        AppwriteJsonMapper.mapDocuments(res, AppwriteJsonMapper::toPublicProfile).firstOrNull()
    } catch (_: Exception) {
        null
    }

    suspend fun updateProfile(
        displayName: String,
        newBivaId: String,
        bio: String,
        countryCode: String,
        avatarUrl: String?,
        coverUrl: String?,
        discoverable: Boolean
    ): Result<Unit> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        val cleanHandle = newBivaId.trim().removePrefix("@").lowercase()
        return try {
            require(displayName.trim().length in 1..60) { "Display name must be 1 to 60 characters" }
            require(cleanHandle.matches(Regex("^[a-z0-9_]{3,24}$"))) {
                "Biva ID must be 3-24 lowercase letters, numbers, or underscores"
            }

            val conflictRes = appwrite.listDocuments(
                "profiles",
                listOf(AppwriteQuery.equal("biva_id", cleanHandle), AppwriteQuery.limit(1))
            )
            val conflictDocs = conflictRes.optJSONArray("documents")
            val existingOwner = conflictDocs?.optJSONObject(0)?.optString("user_id").orEmpty()
            if (existingOwner.isNotBlank() && existingOwner != uid) {
                return Result.failure(IllegalStateException("That Biva ID (@$cleanHandle) is already taken."))
            }

            val updates = JSONObject()
                .put("display_name", displayName.trim().take(60))
                .put("biva_id", cleanHandle)
                .put("bio", bio.trim().take(300))
                .put("country_code", countryCode.take(10))
                .put("discoverable", discoverable)
            if (avatarUrl != null) updates.put("avatar_url", avatarUrl.take(1000))
            if (coverUrl != null) updates.put("cover_url", coverUrl.take(1000))

            appwrite.updateDocument("profiles", uid, updates)
            runCatching {
                val hashesRes = appwrite.listDocuments(
                    "phone_hashes",
                    listOf(AppwriteQuery.equal("user_id", uid), AppwriteQuery.limit(10))
                )
                val hashDocs = hashesRes.optJSONArray("documents")
                if (hashDocs != null) {
                    for (i in 0 until hashDocs.length()) {
                        val docId = hashDocs.optJSONObject(i)?.optString("\$id").orEmpty()
                        if (docId.isNotBlank()) {
                            appwrite.updateDocument(
                                "phone_hashes",
                                docId,
                                JSONObject()
                                    .put("display_name", displayName.trim().take(60))
                                    .put("biva_id", cleanHandle)
                            )
                        }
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

    suspend fun toggleFollow(target: PublicProfile, currentlyFollowing: Boolean): Result<Unit> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        if (uid == target.userId) return Result.success(Unit)
        return try {
            val edgeId = "fl_${InternationalSupport.sha256Hex("${uid}_${target.userId}").take(30)}"
            if (currentlyFollowing) {
                appwrite.deleteDocument("follow_edges", edgeId)
            } else {
                val myProfile = appwrite.getDocumentOrNull("profiles", uid)?.let(AppwriteJsonMapper::toPublicProfile)
                val myName = myProfile?.displayName?.ifBlank { null } ?: "Biva User"
                val myHandle = myProfile?.bivaId?.ifBlank { null } ?: "biva"
                appwrite.upsertDocument(
                    collectionId = "follow_edges",
                    documentId = edgeId,
                    data = JSONObject()
                        .put("follower_uid", uid)
                        .put("target_uid", target.userId)
                        .put("follower_name", myName.take(60))
                        .put("follower_biva_id", myHandle.take(24)),
                    permissions = listOf(
                        "read(\"users\")",
                        "update(\"user:$uid\")",
                        "delete(\"user:$uid\")"
                    )
                )
                runCatching {
                    appwrite.createDocument(
                        collectionId = "notifications",
                        data = JSONObject()
                            .put("recipient_id", target.userId)
                            .put("sender_id", uid)
                            .put("sender_name", myName.take(60))
                            .put("type", "follow")
                            .put("title", "New Follower")
                            .put("body", "$myName (@$myHandle) started following you.")
                            .put("reference_id", uid)
                            .put("read", false),
                        permissions = listOf(
                            "read(\"user:${target.userId}\")",
                            "read(\"user:$uid\")",
                            "update(\"user:${target.userId}\")",
                            "delete(\"user:${target.userId}\")"
                        )
                    )
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addFriend(target: PublicProfile): Result<Unit> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val docId = "fr_${InternationalSupport.sha256Hex("${uid}_${target.userId}").take(30)}"
            appwrite.upsertDocument(
                collectionId = "friend_contacts",
                documentId = docId,
                data = JSONObject()
                    .put("owner_uid", uid)
                    .put("friend_uid", target.userId)
                    .put("display_name", target.displayName.take(60))
                    .put("biva_id", target.bivaId.take(24))
                    .put("avatar_url", target.avatarUrl.take(1000)),
                permissions = listOf(
                    "read(\"user:$uid\")",
                    "update(\"user:$uid\")",
                    "delete(\"user:$uid\")"
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun removeFriend(friendUid: String): Result<Unit> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val docId = "fr_${InternationalSupport.sha256Hex("${uid}_$friendUid").take(30)}"
            appwrite.deleteDocument("friend_contacts", docId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun blockUser(target: PublicProfile): Result<Unit> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val docId = "bl_${InternationalSupport.sha256Hex("${uid}_${target.userId}").take(30)}"
            appwrite.upsertDocument(
                collectionId = "blocked_users",
                documentId = docId,
                data = JSONObject()
                    .put("owner_uid", uid)
                    .put("blocked_uid", target.userId)
                    .put("biva_id", target.bivaId.take(24))
                    .put("display_name", target.displayName.take(60)),
                permissions = listOf(
                    "read(\"user:$uid\")",
                    "update(\"user:$uid\")",
                    "delete(\"user:$uid\")"
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun unblockUser(blockedUid: String): Result<Unit> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val docId = "bl_${InternationalSupport.sha256Hex("${uid}_$blockedUid").take(30)}"
            appwrite.deleteDocument("blocked_users", docId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun submitReport(
        targetUserId: String,
        targetContentId: String = "",
        reason: String,
        details: String
    ): Result<Unit> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val payload = JSONObject()
                .put("reporter_id", uid)
                .put("target_user_id", targetUserId.take(128))
                .put("target_content_id", targetContentId.take(128))
                .put("reason", reason.trim().take(100))
                .put("details", details.trim().take(1000))
                .put("status", "open")
            appwrite.createDocument(
                collectionId = "reports",
                data = payload,
                permissions = listOf(
                    "read(\"user:$uid\")",
                    "read(\"label:admin\")",
                    "update(\"label:admin\")",
                    "delete(\"label:admin\")"
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updatePrivatePreferences(
        readReceiptsEnabled: Boolean? = null,
        lowDataMode: Boolean? = null,
        language: String? = null,
        themeMode: String? = null,
        pushEnabled: Boolean? = null
    ): Result<Unit> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        val updates = JSONObject()
        if (readReceiptsEnabled != null) updates.put("read_receipts_enabled", readReceiptsEnabled)
        if (lowDataMode != null) updates.put("low_data_mode", lowDataMode)
        if (language != null) updates.put("language", language)
        if (themeMode != null) updates.put("theme_mode", themeMode)
        if (pushEnabled != null) updates.put("push_enabled", pushEnabled)
        if (updates.length() == 0) return Result.success(Unit)
        return try {
            appwrite.updateDocument("private_user_info", uid, updates)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun discoverContactsFromDevice(context: Context): Result<List<PhoneHashLookup>> = withContext(Dispatchers.IO) {
        try {
            val uid = appwrite.requireUserId()
            val hashes = mutableSetOf<String>()
            val cursor = context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                null,
                null,
                null
            )
            cursor?.use { c ->
                val idx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (c.moveToNext() && hashes.size < 60) {
                    if (idx >= 0) {
                        val raw = c.getString(idx).orEmpty()
                        val e164 = InternationalSupport.normalizeArbitraryE164(raw)
                        if (e164 != null) {
                            hashes.add(InternationalSupport.sha256Hex(e164))
                        }
                    }
                }
            }
            if (hashes.isEmpty()) return@withContext Result.success(emptyList())
            val res = appwrite.listDocuments(
                "phone_hashes",
                listOf(
                    AppwriteQuery.equalAny("phone_hash", hashes.toList()),
                    AppwriteQuery.equal("discoverable_by_phone", true),
                    AppwriteQuery.limit(60)
                )
            )
            val matched = AppwriteJsonMapper.mapDocuments(res, AppwriteJsonMapper::toPhoneHashLookup)
                .filter { it.userId != uid }
            Result.success(matched)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun checkIsAdmin(): Boolean {
        val uid = appwrite.currentUserId() ?: return false
        return try {
            appwrite.getDocumentOrNull("admins", uid) != null
        } catch (_: Exception) {
            false
        }
    }

    suspend fun fetchAllReportsForAdmin(): Result<List<AbuseReport>> = try {
        val res = appwrite.listDocuments(
            "reports",
            listOf(AppwriteQuery.orderDesc("\$createdAt"), AppwriteQuery.limit(50))
        )
        Result.success(AppwriteJsonMapper.mapDocuments(res, AppwriteJsonMapper::toAbuseReport))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun updateReportStatus(reportId: String, status: String): Result<Unit> = try {
        appwrite.updateDocument("reports", reportId, JSONObject().put("status", status))
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
