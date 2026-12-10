package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.data.appwrite.AppwriteClient
import com.example.data.appwrite.AppwriteConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.util.UUID

data class UploadedMediaResult(
    val downloadUrl: String,
    val thumbnailUrl: String = ""
)

class MediaUploadHelper(
    private val context: Context,
    private val appwrite: AppwriteClient
) {
    companion object {
        private const val MAX_MEDIA_BYTES = 50L * 1024L * 1024L
    }

    private fun filePermissions(userId: String): List<String> = listOf(
        "read(\"any\")",
        "delete(\"user:$userId\")"
    )

    suspend fun uploadImageUri(
        uri: Uri,
        folder: String,
        userId: String,
        lowDataMode: Boolean,
        onProgress: (Float) -> Unit = {}
    ): Result<UploadedMediaResult> = withContext(Dispatchers.IO) {
        try {
            val bytes = compressImage(uri, lowDataMode)
                ?: return@withContext Result.failure(IllegalArgumentException("Unable to read selected image"))
            val fileName = "${folder}_${UUID.randomUUID().toString().take(8)}.jpg"
            val url = appwrite.uploadToStorage(
                bucketId = AppwriteConfig.mediaBucketId,
                fileName = fileName,
                bytes = bytes,
                mimeType = "image/jpeg",
                permissions = filePermissions(userId),
                onProgress = onProgress
            )
            Result.success(UploadedMediaResult(downloadUrl = url))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("MediaUpload", "Image upload failed", e)
            Result.failure(
                IllegalStateException(
                    "Storage upload failed (${e.localizedMessage ?: "error"}). Ensure '${AppwriteConfig.mediaBucketId}' bucket is created in Appwrite."
                )
            )
        }
    }

    suspend fun uploadVideoUri(
        uri: Uri,
        folder: String,
        userId: String,
        lowDataMode: Boolean,
        onProgress: (Float) -> Unit = {}
    ): Result<UploadedMediaResult> = withContext(Dispatchers.IO) {
        var tempFile: File? = null
        try {
            val resolvedLength = resolveContentLength(uri)
            if (resolvedLength > MAX_MEDIA_BYTES) {
                return@withContext Result.failure(
                    IllegalArgumentException("Video exceeds 50 MB limit.")
                )
            }

            var thumbUrl = ""
            val thumbBytes = extractVideoThumbnail(uri, lowDataMode)
            if (thumbBytes != null) {
                thumbUrl = runCatching {
                    appwrite.uploadToStorage(
                        bucketId = AppwriteConfig.mediaBucketId,
                        fileName = "${folder}_thumb_${UUID.randomUUID().toString().take(8)}.jpg",
                        bytes = thumbBytes,
                        mimeType = "image/jpeg",
                        permissions = filePermissions(userId)
                    )
                }.getOrDefault("")
            }

            val fileName = "${folder}_${UUID.randomUUID().toString().take(8)}.mp4"
            val videoUrl = if (resolvedLength > 0L) {
                appwrite.uploadStreamToStorage(
                    bucketId = AppwriteConfig.mediaBucketId,
                    fileName = fileName,
                    contentLength = resolvedLength,
                    mimeType = "video/mp4",
                    openStream = { context.contentResolver.openInputStream(uri) },
                    permissions = filePermissions(userId),
                    onProgress = onProgress
                )
            } else {
                val cacheCopy = File.createTempFile("biva_vid_", ".mp4", context.cacheDir)
                tempFile = cacheCopy
                val input = context.contentResolver.openInputStream(uri)
                    ?: return@withContext Result.failure(IllegalArgumentException("Unable to read selected video"))
                var totalCopied = 0L
                input.use { src ->
                    cacheCopy.outputStream().use { dst ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = src.read(buffer)
                            if (read == -1) break
                            totalCopied += read
                            if (totalCopied > MAX_MEDIA_BYTES) {
                                return@withContext Result.failure(
                                    IllegalArgumentException("Video exceeds 50 MB limit.")
                                )
                            }
                            dst.write(buffer, 0, read)
                        }
                    }
                }
                appwrite.uploadStreamToStorage(
                    bucketId = AppwriteConfig.mediaBucketId,
                    fileName = fileName,
                    contentLength = cacheCopy.length(),
                    mimeType = "video/mp4",
                    openStream = { FileInputStream(cacheCopy) },
                    permissions = filePermissions(userId),
                    onProgress = onProgress
                )
            }
            Result.success(UploadedMediaResult(downloadUrl = videoUrl, thumbnailUrl = thumbUrl))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("MediaUpload", "Video upload failed", e)
            Result.failure(
                IllegalStateException(
                    "Video upload failed (${e.localizedMessage ?: "error"}). Ensure '${AppwriteConfig.mediaBucketId}' bucket is created in Appwrite."
                )
            )
        } finally {
            runCatching { tempFile?.delete() }
        }
    }

    suspend fun uploadAudioFile(
        file: File,
        userId: String,
        onProgress: (Float) -> Unit = {}
    ): Result<UploadedMediaResult> = withContext(Dispatchers.IO) {
        try {
            val fileLength = file.length()
            if (fileLength <= 0L) {
                return@withContext Result.failure(IllegalArgumentException("Audio recording is empty"))
            }
            if (fileLength > MAX_MEDIA_BYTES) {
                return@withContext Result.failure(IllegalArgumentException("Voice note exceeds 50 MB limit"))
            }
            val fileName = "voice_${UUID.randomUUID().toString().take(8)}.m4a"
            val url = appwrite.uploadStreamToStorage(
                bucketId = AppwriteConfig.mediaBucketId,
                fileName = fileName,
                contentLength = fileLength,
                mimeType = "audio/mp4",
                openStream = { FileInputStream(file) },
                permissions = filePermissions(userId),
                onProgress = onProgress
            )
            Result.success(UploadedMediaResult(downloadUrl = url))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("MediaUpload", "Audio upload failed", e)
            Result.failure(
                IllegalStateException(
                    "Voice upload failed (${e.localizedMessage ?: "error"}). Ensure '${AppwriteConfig.mediaBucketId}' bucket is created in Appwrite."
                )
            )
        }
    }

    private fun resolveContentLength(uri: Uri): Long {
        val queried = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && c.moveToFirst() && !c.isNull(idx)) c.getLong(idx) else -1L
            } ?: -1L
        }.getOrDefault(-1L)
        if (queried > 0L) return queried
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        }.getOrDefault(-1L)
    }

    private fun compressImage(uri: Uri, lowDataMode: Boolean): ByteArray? {
        val input = context.contentResolver.openInputStream(uri) ?: return null
        val original = input.use { BitmapFactory.decodeStream(it) } ?: return null
        val maxDim = if (lowDataMode) 720 else 1280
        val quality = if (lowDataMode) 60 else 82
        val scale = minOf(maxDim.toFloat() / original.width, maxDim.toFloat() / original.height, 1f)
        val target = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                original,
                (original.width * scale).toInt().coerceAtLeast(1),
                (original.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            original
        }
        val out = ByteArrayOutputStream()
        target.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (target !== original) target.recycle()
        original.recycle()
        return out.toByteArray()
    }

    private fun extractVideoThumbnail(uri: Uri, lowDataMode: Boolean): ByteArray? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val frame = retriever.getFrameAtTime(500_000L) ?: return null
            val out = ByteArrayOutputStream()
            frame.compress(Bitmap.CompressFormat.JPEG, if (lowDataMode) 55 else 75, out)
            frame.recycle()
            out.toByteArray()
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }
}
