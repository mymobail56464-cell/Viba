package com.example.data.appwrite

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private val Context.appwriteSessionStore by preferencesDataStore(name = "biva_appwrite_session")

data class AppwriteSession(
    val sessionId: String,
    val sessionSecret: String,
    val authMode: String = "cookie", // "cookie" | "session"
    val userId: String,
    val email: String = "",
    val phone: String = "",
    val emailVerified: Boolean = false,
    val displayName: String = "",
    val avatarUrl: String = ""
)

class AppwriteException(
    val statusCode: Int,
    override val message: String
) : Exception(message)

object AppwriteConfig {
    val endpoint: String
        get() = BuildConfig.APPWRITE_ENDPOINT.trim().trimEnd('/')

    val projectId: String
        get() = BuildConfig.APPWRITE_PROJECT_ID.trim()

    val databaseId: String
        get() = BuildConfig.APPWRITE_DATABASE_ID.trim()

    val mediaBucketId: String
        get() = BuildConfig.APPWRITE_MEDIA_BUCKET_ID.trim()

    val callbackScheme: String
        get() = "appwrite-callback-$projectId"

    fun isConfigured(): Boolean =
        endpoint.startsWith("https://") && projectId.isNotBlank()
}

object AppwriteQuery {
    fun equal(attribute: String, value: Any): String =
        JSONObject()
            .put("method", "equal")
            .put("attribute", attribute)
            .put("values", JSONArray(listOf(value)))
            .toString()

    fun equalAny(attribute: String, values: List<Any>): String =
        JSONObject()
            .put("method", "equal")
            .put("attribute", attribute)
            .put("values", JSONArray(values))
            .toString()

    fun contains(attribute: String, value: String): String =
        JSONObject()
            .put("method", "contains")
            .put("attribute", attribute)
            .put("values", JSONArray(listOf(value)))
            .toString()

    fun orderDesc(attribute: String): String =
        JSONObject()
            .put("method", "orderDesc")
            .put("attribute", attribute)
            .toString()

    fun orderAsc(attribute: String): String =
        JSONObject()
            .put("method", "orderAsc")
            .put("attribute", attribute)
            .toString()

    fun limit(count: Long): String =
        JSONObject()
            .put("method", "limit")
            .put("values", JSONArray(listOf(count)))
            .toString()
}

data class AppwriteHttpResult(
    val json: JSONObject,
    val sessionSecret: String?,
    val authMode: String
)

class AppwriteClient(private val appContext: Context) {

    private object Keys {
        val SESSION_ID = stringPreferencesKey("session_id")
        val SESSION_SECRET = stringPreferencesKey("session_secret")
        val AUTH_MODE = stringPreferencesKey("auth_mode")
        val USER_ID = stringPreferencesKey("user_id")
        val EMAIL = stringPreferencesKey("email")
        val PHONE = stringPreferencesKey("phone")
        val EMAIL_VERIFIED = booleanPreferencesKey("email_verified")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val AVATAR_URL = stringPreferencesKey("avatar_url")
    }

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val clientScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private val _sessionFlow = MutableStateFlow<AppwriteSession?>(null)
    val sessionFlow: StateFlow<AppwriteSession?> = _sessionFlow.asStateFlow()

    private val _sessionLoaded = MutableStateFlow(false)
    val sessionLoaded: StateFlow<Boolean> = _sessionLoaded.asStateFlow()

    private val _collectionChanges = MutableSharedFlow<String>(extraBufferCapacity = 64)
    private var realtimeSocket: WebSocket? = null
    private var reconnectJob: Job? = null
    @Volatile
    private var manualDisconnect = false
    private var currentRealtimeSecret: String? = null

    init {
        clientScope.launch {
            restoreSavedSession()
        }
    }

    fun currentSession(): AppwriteSession? = _sessionFlow.value

    fun currentUserId(): String? = _sessionFlow.value?.userId

    fun requireUserId(): String =
        _sessionFlow.value?.userId ?: throw IllegalStateException("Authentication required")

    fun encodeParam(value: String): String = URLEncoder.encode(value, "UTF-8")

    suspend fun restoreSavedSession() {
        try {
            val prefs = appContext.appwriteSessionStore.data.first()
            val secret = prefs[Keys.SESSION_SECRET].orEmpty()
            val userId = prefs[Keys.USER_ID].orEmpty()
            if (secret.isNotBlank() && userId.isNotBlank()) {
                val restored = AppwriteSession(
                    sessionId = prefs[Keys.SESSION_ID].orEmpty(),
                    sessionSecret = secret,
                    authMode = prefs[Keys.AUTH_MODE].orEmpty().ifBlank { "cookie" },
                    userId = userId,
                    email = prefs[Keys.EMAIL].orEmpty(),
                    phone = prefs[Keys.PHONE].orEmpty(),
                    emailVerified = prefs[Keys.EMAIL_VERIFIED] ?: false,
                    displayName = prefs[Keys.DISPLAY_NAME].orEmpty(),
                    avatarUrl = prefs[Keys.AVATAR_URL].orEmpty()
                )
                _sessionFlow.value = restored
                ensureRealtimeConnected(restored)
            }
        } catch (e: Exception) {
            Log.w("Appwrite", "Failed to restore session", e)
        } finally {
            _sessionLoaded.value = true
        }
    }

    suspend fun saveSession(session: AppwriteSession) {
        _sessionFlow.value = session
        _sessionLoaded.value = true
        appContext.appwriteSessionStore.edit { prefs ->
            prefs[Keys.SESSION_ID] = session.sessionId
            prefs[Keys.SESSION_SECRET] = session.sessionSecret
            prefs[Keys.AUTH_MODE] = session.authMode
            prefs[Keys.USER_ID] = session.userId
            prefs[Keys.EMAIL] = session.email
            prefs[Keys.PHONE] = session.phone
            prefs[Keys.EMAIL_VERIFIED] = session.emailVerified
            prefs[Keys.DISPLAY_NAME] = session.displayName
            prefs[Keys.AVATAR_URL] = session.avatarUrl
        }
        ensureRealtimeConnected(session)
    }

    suspend fun clearSession() {
        _sessionFlow.value = null
        disconnectRealtime()
        appContext.appwriteSessionStore.edit { it.clear() }
    }

    fun requireConfigured() {
        if (!AppwriteConfig.isConfigured()) {
            throw AppwriteException(
                400,
                "Appwrite endpoint or Project ID is missing."
            )
        }
    }

    suspend fun requestRaw(
        method: String,
        path: String,
        body: JSONObject? = null,
        overrideSessionSecret: String? = null,
        overrideAuthMode: String? = null
    ): AppwriteHttpResult = withContext(Dispatchers.IO) {
        requireConfigured()
        val builder = Request.Builder()
            .url("${AppwriteConfig.endpoint}/${path.trimStart('/')}")
            .addHeader("X-Appwrite-Project", AppwriteConfig.projectId)
            .addHeader("X-Appwrite-Response-Format", "1.6.0")
            .addHeader("X-Fallback-Cookies", "true")

        val secret = overrideSessionSecret ?: _sessionFlow.value?.sessionSecret
        val mode = overrideAuthMode ?: _sessionFlow.value?.authMode ?: "cookie"
        if (!secret.isNullOrBlank()) {
            if (mode == "session") {
                builder.addHeader("X-Appwrite-Session", secret)
            } else {
                builder.addHeader("Cookie", "a_session_${AppwriteConfig.projectId}=$secret")
                builder.addHeader(
                    "X-Fallback-Cookies",
                    JSONObject().put("a_session_${AppwriteConfig.projectId}", secret).toString()
                )
            }
        }

        val requestBody = body?.toString()?.toRequestBody(jsonMedia)
        if (requestBody != null) {
            builder.addHeader("Content-Type", "application/json")
        } else if (method == "POST" || method == "PUT" || method == "PATCH") {
            builder.addHeader("Content-Type", "application/json")
        }

        val effectiveBody = if (requestBody == null && (method == "POST" || method == "PUT" || method == "PATCH")) {
            "{}".toRequestBody(jsonMedia)
        } else {
            requestBody
        }
        builder.method(method, effectiveBody)

        httpClient.newCall(builder.build()).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (response.code == 401 && _sessionFlow.value != null && overrideSessionSecret == null) {
                val msg = parseErrorMessage(raw, response.code)
                if (msg.contains("session", ignoreCase = true) || msg.contains("scope", ignoreCase = true)) {
                    clearSession()
                }
            }
            if (!response.isSuccessful) {
                throw AppwriteException(response.code, parseErrorMessage(raw, response.code))
            }
            val parsedJson = if (raw.isBlank()) JSONObject() else JSONObject(raw)
            val (extractedSecret, extractedMode) = extractSessionSecret(response, parsedJson)
            AppwriteHttpResult(parsedJson, extractedSecret, extractedMode)
        }
    }

    suspend fun listDocuments(
        collectionId: String,
        queries: List<String> = emptyList()
    ): JSONObject {
        val qs = if (queries.isEmpty()) {
            ""
        } else {
            "?" + queries.joinToString("&") { "queries[]=${encodeParam(it)}" }
        }
        return requestRaw(
            method = "GET",
            path = "databases/${AppwriteConfig.databaseId}/collections/$collectionId/documents$qs"
        ).json
    }

    suspend fun getDocumentOrNull(
        collectionId: String,
        documentId: String
    ): JSONObject? = try {
        requestRaw(
            method = "GET",
            path = "databases/${AppwriteConfig.databaseId}/collections/$collectionId/documents/${encodeParam(documentId)}"
        ).json
    } catch (e: AppwriteException) {
        if (e.statusCode == 404) null else throw e
    }

    suspend fun createDocument(
        collectionId: String,
        documentId: String = "unique()",
        data: JSONObject,
        permissions: List<String> = emptyList()
    ): JSONObject {
        val payload = JSONObject()
            .put("documentId", documentId)
            .put("data", data)
        if (permissions.isNotEmpty()) {
            payload.put("permissions", JSONArray(permissions))
        }
        return requestRaw(
            method = "POST",
            path = "databases/${AppwriteConfig.databaseId}/collections/$collectionId/documents",
            body = payload
        ).json
    }

    suspend fun updateDocument(
        collectionId: String,
        documentId: String,
        data: JSONObject,
        permissions: List<String>? = null
    ): JSONObject {
        val payload = JSONObject().put("data", data)
        if (permissions != null) {
            payload.put("permissions", JSONArray(permissions))
        }
        return requestRaw(
            method = "PATCH",
            path = "databases/${AppwriteConfig.databaseId}/collections/$collectionId/documents/${encodeParam(documentId)}",
            body = payload
        ).json
    }

    suspend fun upsertDocument(
        collectionId: String,
        documentId: String,
        data: JSONObject,
        permissions: List<String> = emptyList()
    ): JSONObject {
        return try {
            updateDocument(collectionId, documentId, data, permissions)
        } catch (e: AppwriteException) {
            if (e.statusCode == 404) {
                createDocument(collectionId, documentId, data, permissions)
            } else {
                throw e
            }
        }
    }

    suspend fun deleteDocument(collectionId: String, documentId: String) {
        try {
            requestRaw(
                method = "DELETE",
                path = "databases/${AppwriteConfig.databaseId}/collections/$collectionId/documents/${encodeParam(documentId)}"
            )
        } catch (e: AppwriteException) {
            if (e.statusCode != 404) throw e
        }
    }

    suspend fun uploadToStorage(
        bucketId: String = AppwriteConfig.mediaBucketId,
        fileId: String = "unique()",
        fileName: String,
        bytes: ByteArray,
        mimeType: String,
        permissions: List<String> = emptyList(),
        onProgress: (Float) -> Unit = {}
    ): String = uploadMultipartFile(
        bucketId = bucketId,
        fileId = fileId,
        fileName = fileName,
        fileBody = ProgressByteRequestBody(bytes, mimeType, onProgress),
        permissions = permissions,
        onProgress = onProgress
    )

    suspend fun uploadStreamToStorage(
        bucketId: String = AppwriteConfig.mediaBucketId,
        fileId: String = "unique()",
        fileName: String,
        contentLength: Long,
        mimeType: String,
        openStream: () -> InputStream?,
        permissions: List<String> = emptyList(),
        onProgress: (Float) -> Unit = {}
    ): String = uploadMultipartFile(
        bucketId = bucketId,
        fileId = fileId,
        fileName = fileName,
        fileBody = ProgressStreamRequestBody(contentLength, mimeType, openStream, onProgress),
        permissions = permissions,
        onProgress = onProgress
    )

    private suspend fun uploadMultipartFile(
        bucketId: String,
        fileId: String,
        fileName: String,
        fileBody: RequestBody,
        permissions: List<String>,
        onProgress: (Float) -> Unit
    ): String = withContext(Dispatchers.IO) {
        requireConfigured()
        val session = _sessionFlow.value
            ?: throw AppwriteException(401, "Authentication required for storage upload")

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("fileId", fileId)
            .addFormDataPart("file", fileName, fileBody)
        permissions.forEach { perm ->
            multipart.addFormDataPart("permissions[]", perm)
        }

        val builder = Request.Builder()
            .url("${AppwriteConfig.endpoint}/storage/buckets/$bucketId/files")
            .addHeader("X-Appwrite-Project", AppwriteConfig.projectId)
            .addHeader("X-Appwrite-Response-Format", "1.6.0")
            .post(multipart.build())

        if (session.authMode == "session") {
            builder.addHeader("X-Appwrite-Session", session.sessionSecret)
        } else {
            builder.addHeader("Cookie", "a_session_${AppwriteConfig.projectId}=${session.sessionSecret}")
        }

        val createdId = httpClient.newCall(builder.build()).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw AppwriteException(response.code, parseErrorMessage(raw, response.code))
            }
            JSONObject(raw).optString("\$id")
        }
        onProgress(1f)
        "${AppwriteConfig.endpoint}/storage/buckets/$bucketId/files/$createdId/view?project=${AppwriteConfig.projectId}"
    }

    fun <T> observeCollection(
        vararg collections: String,
        pollIntervalMs: Long = 5000L,
        fetcher: suspend () -> T
    ): Flow<T> = flow {
        emit(fetcher())
        val ticker = flow {
            while (true) {
                delay(pollIntervalMs)
                emit(Unit)
            }
        }
        val watched = collections.toSet()
        merge(
            flow {
                _collectionChanges.collect { changed ->
                    if (changed in watched || changed == "*") {
                        emit(Unit)
                    }
                }
            },
            ticker
        ).collect {
            try {
                emit(fetcher())
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppwriteException) {
                if (e.statusCode == 401 || e.statusCode == 403 || e.statusCode == 404) {
                    throw e
                }
                Log.w("AppwriteObserve", "Transient Appwrite error during refresh: ${e.message}")
            } catch (e: IOException) {
                Log.w("AppwriteObserve", "Transient network error during refresh: ${e.message}")
            }
        }
    }.distinctUntilChanged()

    private fun extractSessionSecret(response: Response, body: JSONObject): Pair<String?, String> {
        val cookieKey = "a_session_${AppwriteConfig.projectId}"
        val fallbackHeader = response.header("X-Fallback-Cookies")
        if (!fallbackHeader.isNullOrBlank()) {
            val secret = runCatching { JSONObject(fallbackHeader).optString(cookieKey) }.getOrNull()
            if (!secret.isNullOrBlank()) {
                return secret to "cookie"
            }
        }
        for (setCookie in response.headers("Set-Cookie")) {
            val prefix = "$cookieKey="
            val idx = setCookie.indexOf(prefix)
            if (idx >= 0) {
                val value = setCookie.substring(idx + prefix.length).substringBefore(";").trim()
                if (value.isNotBlank() && value != "deleted") {
                    return value to "cookie"
                }
            }
        }
        val bodySecret = body.optString("secret")
        if (bodySecret.isNotBlank()) {
            return bodySecret to "session"
        }
        return null to "cookie"
    }

    private fun parseErrorMessage(raw: String, code: Int): String {
        if (raw.isNotBlank()) {
            try {
                val obj = JSONObject(raw)
                val msg = obj.optString("message")
                    .ifBlank { obj.optString("type") }
                if (msg.isNotBlank()) return msg
            } catch (_: Exception) {
            }
        }
        return "Appwrite request failed (HTTP $code)"
    }

    private fun ensureRealtimeConnected(session: AppwriteSession) {
        if (!AppwriteConfig.isConfigured()) return
        if (realtimeSocket != null && currentRealtimeSecret == session.sessionSecret) return
        disconnectRealtime()
        manualDisconnect = false
        currentRealtimeSecret = session.sessionSecret

        val dbId = AppwriteConfig.databaseId
        val channels = listOf(
            "profiles", "private_user_info", "conversations", "messages",
            "call_sessions", "call_candidates", "notifications", "stories",
            "posts", "post_comments", "post_likes", "story_reactions",
            "follow_edges", "friend_contacts", "blocked_users"
        ).joinToString("&") {
            "channels[]=${encodeParam("databases.$dbId.collections.$it.documents")}"
        }

        val wsBase = AppwriteConfig.endpoint
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://")
        val wsUrl = "$wsBase/realtime?project=${encodeParam(AppwriteConfig.projectId)}&$channels"

        val reqBuilder = Request.Builder().url(wsUrl)
        if (session.authMode == "session") {
            reqBuilder.addHeader("X-Appwrite-Session", session.sessionSecret)
        } else {
            reqBuilder.addHeader("Cookie", "a_session_${AppwriteConfig.projectId}=${session.sessionSecret}")
        }

        realtimeSocket = httpClient.newWebSocket(reqBuilder.build(), object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val obj = JSONObject(text)
                    if (obj.optString("type") == "event") {
                        val events = obj.optJSONObject("data")?.optJSONArray("events") ?: return
                        for (i in 0 until events.length()) {
                            val ev = events.optString(i)
                            val marker = ".collections."
                            val start = ev.indexOf(marker)
                            if (start >= 0) {
                                val rest = ev.substring(start + marker.length)
                                val col = rest.substringBefore(".")
                                if (col.isNotBlank()) {
                                    _collectionChanges.tryEmit(col)
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w("AppwriteRealtime", "WebSocket disconnected: ${t.message}")
                realtimeSocket = null
                scheduleRealtimeReconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                realtimeSocket = null
                if (!manualDisconnect) {
                    scheduleRealtimeReconnect()
                }
            }
        })
    }

    private fun scheduleRealtimeReconnect() {
        if (manualDisconnect || _sessionFlow.value == null) return
        if (reconnectJob?.isActive == true) return
        reconnectJob = clientScope.launch {
            delay(5_000L)
            if (!manualDisconnect) {
                _sessionFlow.value?.let { ensureRealtimeConnected(it) }
            }
        }
    }

    private fun disconnectRealtime() {
        manualDisconnect = true
        reconnectJob?.cancel()
        reconnectJob = null
        realtimeSocket?.close(1000, "Session ended")
        realtimeSocket = null
        currentRealtimeSecret = null
    }
}

private class ProgressByteRequestBody(
    private val bytes: ByteArray,
    private val mimeType: String,
    private val onProgress: (Float) -> Unit
) : RequestBody() {
    override fun contentType() = mimeType.toMediaType()
    override fun contentLength(): Long = bytes.size.toLong()

    @Throws(IOException::class)
    override fun writeTo(sink: BufferedSink) {
        val total = bytes.size.coerceAtLeast(1)
        var offset = 0
        val chunkSize = 8192
        while (offset < bytes.size) {
            val count = minOf(chunkSize, bytes.size - offset)
            sink.write(bytes, offset, count)
            offset += count
            onProgress((offset.toFloat() / total.toFloat()).coerceIn(0f, 0.98f))
        }
    }
}

private class ProgressStreamRequestBody(
    private val totalBytes: Long,
    private val mimeType: String,
    private val openStream: () -> InputStream?,
    private val onProgress: (Float) -> Unit
) : RequestBody() {
    override fun contentType() = mimeType.toMediaType()
    override fun contentLength(): Long = if (totalBytes >= 0L) totalBytes else -1L

    @Throws(IOException::class)
    override fun writeTo(sink: BufferedSink) {
        val stream = openStream() ?: throw IOException("Unable to open media stream")
        stream.use { input ->
            val buffer = ByteArray(16 * 1024)
            var uploaded = 0L
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                sink.write(buffer, 0, read)
                uploaded += read
                if (totalBytes > 0L) {
                    onProgress((uploaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.98f))
                }
            }
        }
    }
}
