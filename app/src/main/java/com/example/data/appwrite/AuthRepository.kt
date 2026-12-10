package com.example.data.appwrite

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.example.localization.InternationalSupport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object FounderSpec {
    const val FOUNDER_NAME = "Robin Bro 69"
    const val FOUNDER_HANDLE = "robinbro69"
    const val FOUNDER_EMAIL = "rsrobinvai01@gmail.com"
    const val FOUNDER_PHONE_BD = "+8801724708654"
    const val FOUNDER_PHONE_SA = "+966508116463"
    const val FOUNDER_ATTRIBUTION = "Created by Robin Bro 69"

    fun isVerifiedFounderUser(user: AppwriteSession?): Boolean {
        if (user == null) return false
        val emailMatch = user.emailVerified &&
            user.email.equals(FOUNDER_EMAIL, ignoreCase = true)
        val phoneMatch = user.phone == FOUNDER_PHONE_BD ||
            user.phone == FOUNDER_PHONE_SA
        return emailMatch || phoneMatch
    }
}

class AuthRepository(private val appwrite: AppwriteClient) {

    val sessionFlow: StateFlow<AppwriteSession?> = appwrite.sessionFlow
    val sessionLoaded: StateFlow<Boolean> = appwrite.sessionLoaded

    private val _oauthErrors = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val oauthErrors: SharedFlow<String> = _oauthErrors.asSharedFlow()

    @Volatile
    private var pendingEmailUserId: String = ""

    @Volatile
    private var pendingPhoneUserId: String = ""

    fun currentUser(): AppwriteSession? = appwrite.currentSession()

    fun launchGoogleOAuth2(context: Context): Result<Unit> = try {
        appwrite.requireConfigured()
        val successUrl = "${AppwriteConfig.callbackScheme}://auth"
        val failureUrl = "${AppwriteConfig.callbackScheme}://auth-error"
        val authUrl = "${AppwriteConfig.endpoint}/account/oauth2/token" +
            "?project=${appwrite.encodeParam(AppwriteConfig.projectId)}" +
            "&provider=google" +
            "&success=${appwrite.encodeParam(successUrl)}" +
            "&failure=${appwrite.encodeParam(failureUrl)}"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        Result.success(Unit)
    } catch (e: Exception) {
        Log.e("Auth", "Failed to launch Google OAuth2", e)
        Result.failure(e)
    }

    suspend fun handleOAuthCallback(uri: Uri): Result<Unit> {
        if (uri.scheme != AppwriteConfig.callbackScheme) {
            return Result.success(Unit)
        }
        val error = uri.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            _oauthErrors.tryEmit(error)
            return Result.failure(IllegalStateException(error))
        }
        val userId = uri.getQueryParameter("userId").orEmpty()
        val secret = uri.getQueryParameter("secret").orEmpty()
        if (userId.isBlank() || secret.isBlank()) {
            val msg = "Google sign-in was cancelled or incomplete."
            _oauthErrors.tryEmit(msg)
            return Result.failure(IllegalStateException(msg))
        }
        return try {
            val res = appwrite.requestRaw(
                method = "POST",
                path = "account/sessions/token",
                body = JSONObject()
                    .put("userId", userId)
                    .put("secret", secret)
            )
            completeSessionAndInit(res)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Google OAuth login failed"
            _oauthErrors.tryEmit(msg)
            Result.failure(e)
        }
    }

    suspend fun signInWithEmailPassword(email: String, password: String): Result<Unit> = try {
        val clean = email.trim()
        require(clean.contains("@") && clean.contains(".")) { "Enter a valid email address" }
        require(password.length >= 8) { "Password must be at least 8 characters" }
        val res = appwrite.requestRaw(
            method = "POST",
            path = "account/sessions/email",
            body = JSONObject()
                .put("email", clean)
                .put("password", password)
        )
        completeSessionAndInit(res)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun registerWithEmailPassword(
        name: String,
        email: String,
        password: String
    ): Result<Unit> = try {
        val cleanEmail = email.trim()
        val cleanName = name.trim().ifBlank { cleanEmail.substringBefore("@") }.take(60)
        require(cleanEmail.contains("@") && cleanEmail.contains(".")) { "Enter a valid email address" }
        require(password.length >= 8) { "Password must be at least 8 characters" }
        appwrite.requestRaw(
            method = "POST",
            path = "account",
            body = JSONObject()
                .put("userId", "unique()")
                .put("email", cleanEmail)
                .put("password", password)
                .put("name", cleanName)
        )
        val res = appwrite.requestRaw(
            method = "POST",
            path = "account/sessions/email",
            body = JSONObject()
                .put("email", cleanEmail)
                .put("password", password)
        )
        completeSessionAndInit(res)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun sendEmailOtp(email: String): Result<Unit> = try {
        val clean = email.trim()
        require(clean.contains("@") && clean.contains(".")) { "Enter a valid email address" }
        val res = appwrite.requestRaw(
            method = "POST",
            path = "account/tokens/email",
            body = JSONObject()
                .put("userId", "unique()")
                .put("email", clean)
        ).json
        pendingEmailUserId = res.optString("userId")
        require(pendingEmailUserId.isNotBlank()) { "Appwrite did not return a user token ID." }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun verifyEmailOtp(otpCode: String): Result<Unit> = try {
        require(pendingEmailUserId.isNotBlank()) { "Request an OTP code first." }
        val res = appwrite.requestRaw(
            method = "POST",
            path = "account/sessions/token",
            body = JSONObject()
                .put("userId", pendingEmailUserId)
                .put("secret", otpCode.trim())
        )
        completeSessionAndInit(res)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun sendPhoneOtp(e164Phone: String, linkToCurrentAccount: Boolean): Result<Unit> = try {
        val targetUid = if (linkToCurrentAccount) {
            appwrite.currentUserId() ?: throw IllegalStateException("Not authenticated")
        } else {
            "unique()"
        }
        val res = appwrite.requestRaw(
            method = "POST",
            path = "account/tokens/phone",
            body = JSONObject()
                .put("userId", targetUid)
                .put("phone", e164Phone)
        ).json
        pendingPhoneUserId = res.optString("userId").ifBlank { targetUid }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun verifyPhoneOtp(
        e164Phone: String,
        otpCode: String,
        linkToCurrentAccount: Boolean
    ): Result<Unit> = try {
        val uidForVerify = if (linkToCurrentAccount) {
            appwrite.currentUserId() ?: throw IllegalStateException("Not authenticated")
        } else {
            pendingPhoneUserId
        }
        require(uidForVerify.isNotBlank()) { "Send OTP first." }
        val res = appwrite.requestRaw(
            method = "POST",
            path = "account/sessions/token",
            body = JSONObject()
                .put("userId", uidForVerify)
                .put("secret", otpCode.trim())
        )
        if (linkToCurrentAccount) {
            recordVerifiedLinkedPhone(uidForVerify, e164Phone)
        } else {
            completeSessionAndInit(res, verifiedPhone = e164Phone)
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private suspend fun completeSessionAndInit(
        sessionResult: AppwriteHttpResult,
        verifiedPhone: String? = null
    ) {
        val secret = sessionResult.sessionSecret
            ?: throw IllegalStateException("Appwrite did not return a session secret.")
        val sessionId = sessionResult.json.optString("\$id")
        val userIdFromSession = sessionResult.json.optString("userId")
        val account = appwrite.requestRaw(
            method = "GET",
            path = "account",
            overrideSessionSecret = secret,
            overrideAuthMode = sessionResult.authMode
        ).json

        val uid = account.optString("\$id").ifBlank { userIdFromSession }
        val prefs = account.optJSONObject("prefs")
        val session = AppwriteSession(
            sessionId = sessionId,
            sessionSecret = secret,
            authMode = sessionResult.authMode,
            userId = uid,
            email = account.optString("email"),
            phone = account.optString("phone"),
            emailVerified = account.optBoolean("emailVerification", false),
            displayName = account.optString("name"),
            avatarUrl = prefs?.optString("avatar_url").orEmpty()
        )
        appwrite.saveSession(session)
        ensureUserInitialized(verifiedPhone)
    }

    suspend fun removeLinkedPhone(phoneE164: String): Result<Unit> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val doc = appwrite.getDocumentOrNull("private_user_info", uid)
            val current = doc?.let(AppwriteJsonMapper::toPrivateUserInfo)
            val existingPhones = current?.linkedPhones.orEmpty().filter { it != phoneE164 }
            val nextPrimary = existingPhones.firstOrNull().orEmpty()
            appwrite.updateDocument(
                "private_user_info",
                uid,
                JSONObject()
                    .put("linked_phones", JSONArray(existingPhones))
                    .put("primary_phone", nextPrimary)
            )
            val hashDocId = InternationalSupport.sha256Hex(phoneE164).take(36)
            appwrite.deleteDocument("phone_hashes", hashDocId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun switchActivePrimaryPhone(phoneE164: String): Result<Unit> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val doc = appwrite.getDocumentOrNull("private_user_info", uid)
            val current = doc?.let(AppwriteJsonMapper::toPrivateUserInfo)
            val existingPhones = current?.linkedPhones.orEmpty()
            require(phoneE164 in existingPhones) { "Phone number must be OTP-verified and linked first." }
            appwrite.updateDocument(
                "private_user_info",
                uid,
                JSONObject().put("primary_phone", phoneE164)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun recordVerifiedLinkedPhone(uid: String, phoneE164: String) {
        val doc = appwrite.getDocumentOrNull("private_user_info", uid)
        val current = doc?.let(AppwriteJsonMapper::toPrivateUserInfo)
        val existingPhones = current?.linkedPhones.orEmpty().toMutableList()
        if (!existingPhones.contains(phoneE164) && existingPhones.size < 5) {
            existingPhones.add(phoneE164)
        }
        val primary = current?.primaryPhone?.takeIf { it.isNotBlank() } ?: phoneE164
        appwrite.updateDocument(
            "private_user_info",
            uid,
            JSONObject()
                .put("primary_phone", primary)
                .put("linked_phones", JSONArray(existingPhones))
        )

        val profileDoc = appwrite.getDocumentOrNull("profiles", uid)
        val profile = profileDoc?.let(AppwriteJsonMapper::toPublicProfile)
        val bivaId = profile?.bivaId?.ifBlank { null } ?: "user_${uid.take(6).lowercase()}"
        val displayName = profile?.displayName?.ifBlank { null } ?: "Biva User"
        val fullHash = InternationalSupport.sha256Hex(phoneE164)
        val hashDocId = fullHash.take(36)
        appwrite.upsertDocument(
            collectionId = "phone_hashes",
            documentId = hashDocId,
            data = JSONObject()
                .put("phone_hash", fullHash)
                .put("user_id", uid)
                .put("biva_id", bivaId)
                .put("display_name", displayName)
                .put("discoverable_by_phone", true),
            permissions = listOf(
                "read(\"users\")",
                "update(\"user:$uid\")",
                "delete(\"user:$uid\")"
            )
        )
    }

    suspend fun ensureUserInitialized(verifiedPhone: String? = null): Result<Unit> {
        val user = appwrite.currentSession() ?: return Result.failure(IllegalStateException("Not authenticated"))
        val uid = user.userId
        return try {
            val isFounder = FounderSpec.isVerifiedFounderUser(user)
            val existingProfileDoc = appwrite.getDocumentOrNull("profiles", uid)
            val existingProfile = existingProfileDoc?.let(AppwriteJsonMapper::toPublicProfile)

            val defaultHandle = if (isFounder) {
                FounderSpec.FOUNDER_HANDLE
            } else {
                val base = user.email.substringBefore("@")
                    .lowercase()
                    .filter { it.isLetterOrDigit() || it == '_' }
                    .take(14)
                    .ifBlank { "biva" }
                "${base}_${uid.take(5).lowercase()}"
            }

            val profilePerms = listOf(
                "read(\"users\")",
                "update(\"user:$uid\")",
                "delete(\"user:$uid\")"
            )

            if (existingProfile == null) {
                val displayName = if (isFounder) {
                    FounderSpec.FOUNDER_NAME
                } else {
                    user.displayName.takeIf { it.isNotBlank() }?.take(60) ?: "Biva User"
                }
                val profileJson = JSONObject()
                    .put("user_id", uid)
                    .put("display_name", displayName)
                    .put("biva_id", defaultHandle)
                    .put(
                        "bio",
                        if (isFounder) "Founder & Developer of Biva Connect" else "Connected on Biva Connect"
                    )
                    .put("avatar_url", user.avatarUrl)
                    .put("cover_url", "")
                    .put("country_code", if (isFounder) "BD" else "US")
                    .put("discoverable", true)
                    .put("founder", isFounder)
                    .put("verified", isFounder)
                    .put("role", if (isFounder) "founder" else "user")
                    .put("creator_attribution", if (isFounder) FounderSpec.FOUNDER_ATTRIBUTION else "")
                    .put("presence_status", "online")
                    .put("followers_count", 0L)
                    .put("following_count", 0L)
                appwrite.createDocument("profiles", uid, profileJson, profilePerms)
            } else if (isFounder && !existingProfile.founder) {
                appwrite.updateDocument(
                    "profiles",
                    uid,
                    JSONObject()
                        .put("founder", true)
                        .put("verified", true)
                        .put("role", "founder")
                        .put("biva_id", FounderSpec.FOUNDER_HANDLE)
                        .put("display_name", FounderSpec.FOUNDER_NAME)
                        .put("creator_attribution", FounderSpec.FOUNDER_ATTRIBUTION)
                        .put("presence_status", "online")
                )
            } else {
                appwrite.updateDocument(
                    "profiles",
                    uid,
                    JSONObject().put("presence_status", "online")
                )
            }

            val privateDoc = appwrite.getDocumentOrNull("private_user_info", uid)
            val authPhone = verifiedPhone ?: user.phone
            val privatePerms = listOf(
                "read(\"user:$uid\")",
                "update(\"user:$uid\")",
                "delete(\"user:$uid\")"
            )
            if (privateDoc == null) {
                val phones = listOfNotNull(authPhone.takeIf { it.isNotBlank() })
                appwrite.createDocument(
                    "private_user_info",
                    uid,
                    JSONObject()
                        .put("user_id", uid)
                        .put("email", user.email)
                        .put("primary_phone", authPhone)
                        .put("linked_phones", JSONArray(phones))
                        .put("read_receipts_enabled", true)
                        .put("low_data_mode", false)
                        .put("language", "en")
                        .put("theme_mode", "system")
                        .put("push_enabled", true)
                        .put("fcm_token", ""),
                    privatePerms
                )
            } else {
                val existingPrivate = AppwriteJsonMapper.toPrivateUserInfo(privateDoc)
                if (existingPrivate.email.isBlank() && user.email.isNotBlank()) {
                    runCatching {
                        appwrite.updateDocument(
                            "private_user_info",
                            uid,
                            JSONObject().put("email", user.email)
                        )
                    }
                }
                if (authPhone.isNotBlank()) {
                    recordVerifiedLinkedPhone(uid, authPhone)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("AuthRepository", "Failed to initialize user in Appwrite", e)
            Result.failure(e)
        }
    }

    suspend fun deleteAccount(): Result<Unit> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            runCatching { appwrite.deleteDocument("private_user_info", uid) }
            runCatching { appwrite.deleteDocument("profiles", uid) }
            runCatching { appwrite.requestRaw("DELETE", "account/sessions/current") }
            appwrite.clearSession()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun signOut(
        scope: CoroutineScope,
        onSignOutComplete: () -> Unit = {}
    ) {
        scope.launch {
            withContext(NonCancellable) {
                try {
                    val uid = appwrite.currentUserId()
                    if (uid != null) {
                        runCatching {
                            appwrite.updateDocument(
                                "profiles",
                                uid,
                                JSONObject().put("presence_status", "offline")
                            )
                        }
                        runCatching {
                            appwrite.requestRaw("DELETE", "account/sessions/current")
                        }
                    }
                } catch (e: Exception) {
                    Log.w("Auth", "Failed to sign out cleanly: ${e.message}")
                } finally {
                    appwrite.clearSession()
                    onSignOutComplete()
                }
            }
        }
    }
}
