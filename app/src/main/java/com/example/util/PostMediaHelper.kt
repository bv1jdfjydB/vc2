package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.example.service.FirebaseStorageService
import com.example.service.FirestoreService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.coroutines.resume

data class PreparedPostMedia(
    val mediaType: String, // "NONE", "IMAGE", "VIDEO"
    val imageUrl: String = "",
    val videoUrl: String = "",
    val thumbnailUrl: String = ""
)

data class VoiceUploadPayload(
    val audioUrl: String,
    val contentPayload: String
)

object PostMediaHelper {
    private const val TAG = "PostMediaHelper"
    private const val MAX_IMAGE_DIMENSION = 1280
    private const val MAX_THUMB_DIMENSION = 720
    private const val WEBP_IMAGE_QUALITY = 82
    private const val MAX_UPLOAD_VIDEO_BYTES = 50L * 1024L * 1024L
    private const val MAX_INLINE_AUDIO_RAW_BYTES = 380_000L
    private const val MAX_INLINE_IMAGE_RAW_BYTES = 260_000
    private const val MAX_INLINE_THUMB_RAW_BYTES = 140_000
    private const val FIRESTORE_CHUNK_RAW_BYTES = 300_000
    private const val MAX_FIRESTORE_CHUNKS = 32

    const val FBMEDIA_SCHEME_PREFIX = "fbmedia://"

    fun isVideoUri(context: Context, uri: Uri): Boolean {
        val raw = uri.toString()
        if (raw.startsWith(FBMEDIA_SCHEME_PREFIX, ignoreCase = true)) {
            return isVideoPathString(raw)
        }
        val mime = try {
            context.contentResolver.getType(uri)
        } catch (_: Exception) {
            null
        }
        if (mime != null && mime.startsWith("video/", ignoreCase = true)) {
            return true
        }
        return isVideoPathString(raw)
    }

    fun isVideoSource(mediaUrl: String, videoUrl: String = "", postType: String = ""): Boolean {
        if (videoUrl.isNotBlank()) return true
        if (postType.equals("REEL", ignoreCase = true) && isVideoPathString(mediaUrl)) return true
        return isVideoPathString(mediaUrl)
    }

    fun isImagePathString(source: String): Boolean {
        val lower = source.lowercase().trim()
        return lower.startsWith("data:image/") ||
            lower.startsWith("${FBMEDIA_SCHEME_PREFIX}pi_") ||
            lower.startsWith("${FBMEDIA_SCHEME_PREFIX}img_") ||
            lower.endsWith(".webp") || lower.contains(".webp?") ||
            lower.endsWith(".jpg") || lower.contains(".jpg?") ||
            lower.endsWith(".jpeg") || lower.contains(".jpeg?") ||
            lower.endsWith(".png") || lower.contains(".png?")
    }

    fun isAudioPathString(source: String): Boolean {
        val lower = source.lowercase().trim()
        return lower.startsWith("data:audio/") ||
            lower.startsWith("${FBMEDIA_SCHEME_PREFIX}vm_") ||
            lower.startsWith("${FBMEDIA_SCHEME_PREFIX}vp_") ||
            lower.endsWith(".m4a") || lower.contains(".m4a?") ||
            lower.endsWith(".mp3") || lower.contains(".mp3?") ||
            lower.endsWith(".aac") || lower.contains(".aac?") ||
            lower.endsWith(".ogg") || lower.contains(".ogg?")
    }

    fun isVideoPathString(source: String): Boolean {
        val lower = source.lowercase().trim()
        if (lower.isBlank()) return false
        if (isImagePathString(lower) || isAudioPathString(lower)) return false
        return lower.startsWith(FBMEDIA_SCHEME_PREFIX) ||
            lower.endsWith(".mp4") ||
            lower.contains(".mp4?") ||
            lower.endsWith(".mov") ||
            lower.contains(".mov?") ||
            lower.endsWith(".mkv") ||
            lower.endsWith(".webm") ||
            lower.endsWith(".3gp") ||
            lower.contains("/video/") ||
            lower.contains("video%2f") ||
            lower.contains("video/media")
    }

    /**
     * Stages selected media locally (WebP compressed image or local MP4 + WebP thumbnail)
     * without embedding large Base64 blobs into Firestore.
     */
    suspend fun preparePostMedia(
        context: Context,
        rawMediaUri: String
    ): PreparedPostMedia = withContext(Dispatchers.IO) {
        val trimmed = rawMediaUri.trim()
        if (trimmed.isBlank()) {
            return@withContext PreparedPostMedia(mediaType = "NONE")
        }

        if (trimmed.startsWith("data:image/", ignoreCase = true)) {
            val webpFile = decodeDataUriToWebpFile(context, trimmed)
            val fileUri = webpFile?.let { Uri.fromFile(it).toString() } ?: trimmed
            return@withContext PreparedPostMedia(
                mediaType = "IMAGE",
                imageUrl = fileUri,
                thumbnailUrl = fileUri
            )
        }

        if (trimmed.startsWith(FBMEDIA_SCHEME_PREFIX, ignoreCase = true)) {
            if (isImagePathString(trimmed)) {
                return@withContext PreparedPostMedia(
                    mediaType = "IMAGE",
                    imageUrl = trimmed,
                    thumbnailUrl = ""
                )
            }
            if (isAudioPathString(trimmed)) {
                return@withContext PreparedPostMedia(mediaType = "NONE")
            }
            val localFile = getCachedMediaFile(context, trimmed.removePrefix(FBMEDIA_SCHEME_PREFIX))
            val thumb = if (localFile.exists()) {
                extractVideoThumbnailDataUri(context, Uri.fromFile(localFile).toString())
            } else {
                ""
            }
            return@withContext PreparedPostMedia(
                mediaType = "VIDEO",
                imageUrl = thumb,
                videoUrl = trimmed,
                thumbnailUrl = thumb
            )
        }

        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            return@withContext if (isVideoPathString(trimmed)) {
                val thumbFile = extractVideoThumbnailFile(context, trimmed)
                val thumbUri = thumbFile?.let { Uri.fromFile(it).toString() }.orEmpty()
                PreparedPostMedia(
                    mediaType = "VIDEO",
                    imageUrl = thumbUri.ifBlank { trimmed },
                    videoUrl = trimmed,
                    thumbnailUrl = thumbUri
                )
            } else {
                PreparedPostMedia(
                    mediaType = "IMAGE",
                    imageUrl = trimmed,
                    thumbnailUrl = trimmed
                )
            }
        }

        val parsedUri = Uri.parse(trimmed)
        val isVideo = isVideoUri(context, parsedUri)

        if (isVideo) {
            val savedVideoUri = copyVideoToAppStorage(context, parsedUri) ?: trimmed
            val thumbFile = extractVideoThumbnailFile(context, savedVideoUri)
            val thumbUri = thumbFile?.let { Uri.fromFile(it).toString() }.orEmpty()
            return@withContext PreparedPostMedia(
                mediaType = "VIDEO",
                imageUrl = thumbUri,
                videoUrl = savedVideoUri,
                thumbnailUrl = thumbUri
            )
        } else {
            val webpFile = compressImageToWebpFile(context, parsedUri)
            val stagedUri = if (webpFile != null) {
                Uri.fromFile(webpFile).toString()
            } else {
                copyImageFallbackToAppStorage(context, parsedUri) ?: trimmed
            }
            return@withContext PreparedPostMedia(
                mediaType = "IMAGE",
                imageUrl = stagedUri,
                thumbnailUrl = stagedUri
            )
        }
    }

    /**
     * Compresses (WebP for images, 720p H.264/AAC via Media3 Transformer for videos) and uploads
     * post/reel media directly to Firebase Cloud Storage (`posts/{uid}/...`).
     */
    suspend fun compressAndUploadPostMedia(
        context: Context,
        rawMediaUri: String,
        postId: String = UUID.randomUUID().toString(),
        onProgress: (Float) -> Unit = {}
    ): Result<PreparedPostMedia> = withContext(Dispatchers.IO) {
        val trimmed = rawMediaUri.trim()
        if (trimmed.isBlank()) {
            return@withContext Result.success(PreparedPostMedia(mediaType = "NONE"))
        }
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith(FBMEDIA_SCHEME_PREFIX, ignoreCase = true)
        ) {
            onProgress(1f)
            return@withContext Result.success(preparePostMedia(context, trimmed))
        }

        val firestore = FirestoreService.getInstance(context)
        val staged = preparePostMedia(context, trimmed)
        if (staged.mediaType == "VIDEO") {
            val rawVideoPath = staged.videoUrl.ifBlank { trimmed }
            val parsedVideo = Uri.parse(rawVideoPath)
            val compressedVideoFile = compressVideoTo720pFile(context, parsedVideo)
                ?: uriToUploadableFile(context, parsedVideo, "vid_upload_${UUID.randomUUID()}.mp4")
                ?: return@withContext Result.failure(IllegalStateException("تعذر قراءة ملف الفيديو للرفع."))

            if (compressedVideoFile.length() > MAX_UPLOAD_VIDEO_BYTES) {
                return@withContext Result.failure(IllegalStateException("حجم الفيديو يتجاوز الحد المسموح (50 ميجابايت)."))
            }

            val videoUpload = FirebaseStorageService.uploadPostVideo(
                file = compressedVideoFile,
                postId = postId,
                onProgress = { p -> onProgress(p * 0.85f) }
            )
            val remoteVideoUrl = videoUpload.getOrNull()?.takeIf { it.isNotBlank() }
                ?: run {
                    // Free Firestore chunked fallback (up to ~9.6 MB across 32 media_chunks)
                    val chunkMediaId = "pv_${postId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(28)}_${System.currentTimeMillis() % 100000}"
                    uploadFileAsFirestoreChunks(
                        file = compressedVideoFile,
                        mediaId = chunkMediaId,
                        mimeType = "video/mp4",
                        firestoreService = firestore,
                        onProgress = { p -> onProgress(p * 0.85f) }
                    ).getOrElse { return@withContext Result.failure(it) }
                }

            val thumbFile = extractVideoThumbnailFile(context, Uri.fromFile(compressedVideoFile).toString())
            val remoteThumbUrl = if (thumbFile != null) {
                FirebaseStorageService.uploadPostImage(
                    file = thumbFile,
                    postId = postId,
                    isThumbnail = true,
                    onProgress = { p -> onProgress(0.85f + p * 0.15f) }
                ).getOrNull()?.takeIf { it.isNotBlank() }
                    ?: encodeImageFileAsCompactWebpDataUri(context, thumbFile, MAX_INLINE_THUMB_RAW_BYTES)
                    ?: ""
            } else {
                ""
            }
            onProgress(1f)
            return@withContext Result.success(
                PreparedPostMedia(
                    mediaType = "VIDEO",
                    imageUrl = remoteThumbUrl,
                    videoUrl = remoteVideoUrl,
                    thumbnailUrl = remoteThumbUrl
                )
            )
        } else {
            val parsedImg = Uri.parse(staged.imageUrl.ifBlank { trimmed })
            val webpFile = compressImageToWebpFile(context, parsedImg)
                ?: uriToUploadableFile(context, parsedImg, "img_upload_${UUID.randomUUID()}.webp")
                ?: return@withContext Result.failure(IllegalStateException("تعذر تجهيز الصورة للرفع."))

            val imgUpload = FirebaseStorageService.uploadPostImage(
                file = webpFile,
                postId = postId,
                isThumbnail = false,
                onProgress = onProgress
            )
            val remoteUrl = imgUpload.getOrNull()?.takeIf { it.isNotBlank() }
            if (remoteUrl != null) {
                return@withContext Result.success(
                    PreparedPostMedia(
                        mediaType = "IMAGE",
                        imageUrl = remoteUrl,
                        thumbnailUrl = remoteUrl
                    )
                )
            }
            // Free Firestore fallback 1: compact inline WebP data URI (<= 320 KB raw, keeps thumbnailUrl empty so total doc stays < 500 KB)
            val inlineDataUri = encodeImageFileAsCompactWebpDataUri(context, webpFile, MAX_INLINE_IMAGE_RAW_BYTES)
            if (inlineDataUri != null) {
                onProgress(1f)
                return@withContext Result.success(
                    PreparedPostMedia(
                        mediaType = "IMAGE",
                        imageUrl = inlineDataUri,
                        thumbnailUrl = ""
                    )
                )
            }
            // Free Firestore fallback 2: chunked media_chunks via fbmedia://
            val chunkMediaId = "pi_${postId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(28)}_${System.currentTimeMillis() % 100000}"
            val chunkedImageUrl = uploadFileAsFirestoreChunks(
                file = webpFile,
                mediaId = chunkMediaId,
                mimeType = "image/webp",
                firestoreService = firestore,
                onProgress = onProgress
            ).getOrElse { err ->
                return@withContext Result.failure(imgUpload.exceptionOrNull() ?: err)
            }
            onProgress(1f)
            return@withContext Result.success(
                PreparedPostMedia(
                    mediaType = "IMAGE",
                    imageUrl = chunkedImageUrl,
                    thumbnailUrl = ""
                )
            )
        }
    }

    suspend fun compressAndUploadStoryMedia(
        context: Context,
        rawMediaUri: String,
        storyId: String = UUID.randomUUID().toString(),
        onProgress: (Float) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        val trimmed = rawMediaUri.trim()
        if (trimmed.isBlank()) return@withContext Result.success("")
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith(FBMEDIA_SCHEME_PREFIX, ignoreCase = true)
        ) {
            onProgress(1f)
            return@withContext Result.success(trimmed)
        }

        val parsed = Uri.parse(trimmed)
        val isVideo = !trimmed.startsWith("data:image/", ignoreCase = true) && isVideoUri(context, parsed)
        val fileToUpload = (if (isVideo) {
            compressVideoTo720pFile(context, parsed)
                ?: uriToUploadableFile(context, parsed, "story_vid_${UUID.randomUUID()}.mp4")
        } else if (trimmed.startsWith("data:image/", ignoreCase = true)) {
            decodeDataUriToWebpFile(context, trimmed)
        } else {
            compressImageToWebpFile(context, parsed)
                ?: uriToUploadableFile(context, parsed, "story_img_${UUID.randomUUID()}.webp")
        }) ?: return@withContext Result.failure(IllegalStateException("تعذر ضغط ملف القصة قبل الرفع."))

        val storageRes = FirebaseStorageService.uploadStoryMedia(
            file = fileToUpload,
            storyId = storyId,
            isVideo = isVideo,
            onProgress = onProgress
        )
        val remoteUrl = storageRes.getOrNull()?.takeIf { it.isNotBlank() }
        if (remoteUrl != null) return@withContext Result.success(remoteUrl)

        val firestore = FirestoreService.getInstance(context)
        if (isVideo) {
            val mediaId = "st_${storyId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(28)}_${System.currentTimeMillis() % 100000}"
            return@withContext uploadFileAsFirestoreChunks(
                file = fileToUpload,
                mediaId = mediaId,
                mimeType = "video/mp4",
                firestoreService = firestore,
                onProgress = onProgress
            )
        } else {
            val inlineUri = encodeImageFileAsCompactWebpDataUri(context, fileToUpload, MAX_INLINE_IMAGE_RAW_BYTES)
            if (inlineUri != null) {
                onProgress(1f)
                return@withContext Result.success(inlineUri)
            }
            val mediaId = "img_st_${storyId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(24)}_${System.currentTimeMillis() % 100000}"
            return@withContext uploadFileAsFirestoreChunks(
                file = fileToUpload,
                mediaId = mediaId,
                mimeType = "image/webp",
                firestoreService = firestore,
                onProgress = onProgress
            )
        }
    }

    /**
     * Prepares a Daily Snap image for cross-user Firestore viewing:
     * returns HTTPS Storage URL when available, or a compact inline WebP data:image URI (<= 380 KB raw).
     * Never returns local file://, content://, or fbmedia:// URIs that fail on other users' devices.
     */
    suspend fun compressAndUploadDailySnapImage(
        context: Context,
        rawMediaUri: String,
        snapId: String = UUID.randomUUID().toString(),
        onProgress: (Float) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        val trimmed = rawMediaUri.trim()
        if (trimmed.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("اختر صورة أو فيديو أو التقط لقطة أولاً."))
        }
        if (trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith(FBMEDIA_SCHEME_PREFIX, ignoreCase = true)
        ) {
            onProgress(1f)
            return@withContext Result.success(trimmed)
        }
        if (trimmed.startsWith("data:image/", ignoreCase = true) && trimmed.length <= 720_000) {
            onProgress(1f)
            return@withContext Result.success(trimmed)
        }

        val parsed = Uri.parse(trimmed)
        val isVideo = !trimmed.startsWith("data:image/", ignoreCase = true) &&
            (isVideoPathString(trimmed) || isVideoUri(context, parsed))

        if (isVideo) {
            val videoFile = (compressVideoTo720pFile(context, parsed)
                ?: uriToUploadableFile(context, parsed, "snap_vid_${UUID.randomUUID()}.mp4"))
                ?: return@withContext Result.failure(IllegalStateException("تعذر تجهيز فيديو اللقطة قبل الإرسال."))

            val storageRes = FirebaseStorageService.uploadStoryMedia(
                file = videoFile,
                storyId = "snap_$snapId",
                isVideo = true,
                onProgress = onProgress
            )
            val remoteUrl = storageRes.getOrNull()?.takeIf {
                it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
            }
            if (remoteUrl != null) {
                onProgress(1f)
                return@withContext Result.success(remoteUrl)
            }
            val firestore = FirestoreService.getInstance(context)
            val mediaId = "snap_${snapId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(26)}_${System.currentTimeMillis() % 100000}"
            return@withContext uploadFileAsFirestoreChunks(
                file = videoFile,
                mediaId = mediaId,
                mimeType = "video/mp4",
                firestoreService = firestore,
                onProgress = onProgress
            )
        }

        val webpFile = (if (trimmed.startsWith("data:image/", ignoreCase = true)) {
            decodeDataUriToWebpFile(context, trimmed)
        } else {
            compressImageToWebpFile(context, parsed)
                ?: uriToUploadableFile(context, parsed, "snap_img_${UUID.randomUUID()}.webp")
        }) ?: return@withContext Result.failure(IllegalStateException("تعذر معالجة صورة اللقطة قبل الإرسال."))

        val storageRes = FirebaseStorageService.uploadStoryMedia(
            file = webpFile,
            storyId = "snap_$snapId",
            isVideo = false,
            onProgress = onProgress
        )
        val remoteUrl = storageRes.getOrNull()?.takeIf {
            it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
        }
        if (remoteUrl != null) {
            onProgress(1f)
            return@withContext Result.success(remoteUrl)
        }

        val inlineDataUri = encodeImageFileAsCompactWebpDataUri(context, webpFile, 380_000)
            ?: return@withContext Result.failure(
                storageRes.exceptionOrNull() ?: IllegalStateException("حجم صورة اللقطة كبير جداً أو تعذر تجهيزها للمشاركة.")
            )
        onProgress(1f)
        Result.success(inlineDataUri)
    }

    suspend fun compressAndUploadChatMedia(
        context: Context,
        rawMediaUri: String,
        conversationId: String,
        mediaId: String = UUID.randomUUID().toString(),
        isVideoHint: Boolean? = null,
        onProgress: (Float) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        val trimmed = rawMediaUri.trim()
        if (trimmed.isBlank()) return@withContext Result.failure(IllegalArgumentException("ملف فارغ"))
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith(FBMEDIA_SCHEME_PREFIX, ignoreCase = true)
        ) {
            onProgress(1f)
            return@withContext Result.success(trimmed)
        }

        val parsed = Uri.parse(trimmed)
        val isVideo = isVideoHint ?: (!trimmed.startsWith("data:image/", ignoreCase = true) && isVideoUri(context, parsed))
        val fileToUpload = (if (isVideo) {
            compressVideoTo720pFile(context, parsed)
                ?: uriToUploadableFile(context, parsed, "chat_vid_${UUID.randomUUID()}.mp4")
        } else if (trimmed.startsWith("data:image/", ignoreCase = true)) {
            decodeDataUriToWebpFile(context, trimmed)
        } else {
            compressImageToWebpFile(context, parsed)
                ?: uriToUploadableFile(context, parsed, "chat_img_${UUID.randomUUID()}.webp")
        }) ?: return@withContext Result.failure(IllegalStateException("تعذر ضغط ملف الدردشة قبل الرفع."))

        val storageRes = FirebaseStorageService.uploadChatMedia(
            file = fileToUpload,
            conversationId = conversationId,
            mediaId = mediaId,
            isVideo = isVideo,
            onProgress = onProgress
        )
        val remoteUrl = storageRes.getOrNull()?.takeIf { it.isNotBlank() }
        if (remoteUrl != null) return@withContext Result.success(remoteUrl)

        val firestore = FirestoreService.getInstance(context)
        if (isVideo) {
            val safeId = "cv_${mediaId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(28)}_${System.currentTimeMillis() % 100000}"
            return@withContext uploadFileAsFirestoreChunks(
                file = fileToUpload,
                mediaId = safeId,
                mimeType = "video/mp4",
                firestoreService = firestore,
                onProgress = onProgress
            )
        } else {
            val inlineUri = encodeImageFileAsCompactWebpDataUri(context, fileToUpload, MAX_INLINE_IMAGE_RAW_BYTES)
                ?: return@withContext Result.failure(
                    storageRes.exceptionOrNull() ?: IllegalStateException("تعذر رفع الصورة في الدردشة.")
                )
            onProgress(1f)
            return@withContext Result.success(inlineUri)
        }
    }

    /**
     * Uploads recorded M4A voice notes via Firebase Storage first, then automatically
     * falls back to Free Cloud Firestore (inline audio <= 380 KB in message.content or
     * chunked `media_chunks` via `fbmedia://<id>` up to ~9.6 MB) when Storage is unavailable.
     */
    suspend fun uploadVoiceMessageWithFallback(
        context: Context,
        file: File,
        conversationId: String,
        messageId: String,
        durationMs: Long,
        firestoreService: FirestoreService = FirestoreService.getInstance(context),
        onProgress: (Float) -> Unit = {}
    ): Result<VoiceUploadPayload> = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() <= 0L) {
            return@withContext Result.failure(IllegalArgumentException("ملف الصوت غير موجود أو فارغ."))
        }
        val secsTotal = (durationMs / 1000L).coerceAtLeast(1L)
        val durationLabel = String.format("%02d:%02d", secsTotal / 60L, secsTotal % 60L)

        // Attempt 1: Firebase Cloud Storage
        val storageRes = FirebaseStorageService.uploadVoiceMessage(
            file = file,
            conversationId = conversationId,
            messageId = messageId,
            onProgress = onProgress
        )
        val storageUrl = storageRes.getOrNull()?.takeIf { it.isNotBlank() }
        if (storageUrl != null) {
            onProgress(1f)
            return@withContext Result.success(
                VoiceUploadPayload(
                    audioUrl = storageUrl,
                    contentPayload = durationLabel
                )
            )
        }

        // Attempt 2: Free Cloud Firestore inline audio (<= 380 KB binary => ~507k chars base64 <= 850k content rule)
        if (file.length() <= MAX_INLINE_AUDIO_RAW_BYTES) {
            return@withContext try {
                onProgress(0.45f)
                val bytes = file.readBytes()
                val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                onProgress(1f)
                Result.success(
                    VoiceUploadPayload(
                        audioUrl = "",
                        contentPayload = "data:audio/mp4;base64,$encoded"
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed inline Firestore voice fallback", e)
                Result.failure(e)
            }
        }

        // Attempt 3: Free Cloud Firestore chunked audio (`media_chunks` + `fbmedia://<mediaId>`)
        val mediaId = "vm_${messageId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(28)}_${System.currentTimeMillis() % 100000}"
        val chunkedRes = uploadFileAsFirestoreChunks(
            file = file,
            mediaId = mediaId,
            mimeType = "audio/mp4",
            firestoreService = firestoreService,
            onProgress = onProgress
        )
        chunkedRes.map { fbMediaUrl ->
            VoiceUploadPayload(
                audioUrl = fbMediaUrl,
                contentPayload = durationLabel
            )
        }
    }

    /**
     * Uploads recorded M4A voice posts via Firebase Storage first, then falls back to
     * inline Firestore `data:audio/mp4;base64,...` (<= 380 KB) or chunked `fbmedia://vp_...`.
     */
    suspend fun uploadVoicePostWithFallback(
        context: Context,
        file: File,
        postId: String,
        durationSeconds: Int,
        firestoreService: FirestoreService = FirestoreService.getInstance(context),
        onProgress: (Float) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() <= 0L) {
            return@withContext Result.failure(IllegalArgumentException("الملف الصوتي غير موجود أو فارغ."))
        }
        val storageRes = FirebaseStorageService.uploadPostVoice(
            file = file,
            postId = postId,
            onProgress = onProgress
        )
        val storageUrl = storageRes.getOrNull()?.takeIf { it.isNotBlank() }
        if (storageUrl != null) {
            onProgress(1f)
            return@withContext Result.success(storageUrl)
        }

        if (file.length() <= MAX_INLINE_AUDIO_RAW_BYTES) {
            return@withContext try {
                onProgress(0.45f)
                val bytes = file.readBytes()
                val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                onProgress(1f)
                Result.success("data:audio/mp4;base64,$encoded")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed inline Firestore voice post fallback ($durationSeconds s)", e)
                Result.failure(e)
            }
        }

        val mediaId = "vp_${postId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(28)}_${System.currentTimeMillis() % 100000}"
        uploadFileAsFirestoreChunks(
            file = file,
            mediaId = mediaId,
            mimeType = "audio/mp4",
            firestoreService = firestoreService,
            onProgress = onProgress
        )
    }

    suspend fun uploadFileAsFirestoreChunks(
        file: File,
        mediaId: String,
        mimeType: String,
        firestoreService: FirestoreService,
        onProgress: (Float) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() <= 0L) {
            return@withContext Result.failure(IllegalArgumentException("الملف المطلوب رفعه فارغ."))
        }
        val bytes = try {
            file.readBytes()
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }
        val totalChunks = ((bytes.size + FIRESTORE_CHUNK_RAW_BYTES - 1) / FIRESTORE_CHUNK_RAW_BYTES).coerceAtLeast(1)
        if (totalChunks > MAX_FIRESTORE_CHUNKS) {
            return@withContext Result.failure(
                IllegalStateException("حجم الملف يتجاوز حد التخزين السحابي المجاني (~9.6 ميجابايت).")
            )
        }
        val safeMediaId = mediaId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(60).ifBlank {
            "m_${UUID.randomUUID().toString().take(12)}"
        }
        for (idx in 0 until totalChunks) {
            val start = idx * FIRESTORE_CHUNK_RAW_BYTES
            val end = minOf(start + FIRESTORE_CHUNK_RAW_BYTES, bytes.size)
            val slice = bytes.copyOfRange(start, end)
            val encoded = Base64.encodeToString(slice, Base64.NO_WRAP)
            val res = firestoreService.uploadMediaChunk(
                mediaId = safeMediaId,
                chunkIndex = idx,
                totalChunks = totalChunks,
                mimeType = mimeType,
                encodedData = encoded
            )
            res.getOrElse { return@withContext Result.failure(it) }
            onProgress(((idx + 1).toFloat() / totalChunks.toFloat()).coerceIn(0f, 1f))
        }
        Result.success("$FBMEDIA_SCHEME_PREFIX$safeMediaId")
    }

    private fun encodeImageFileAsCompactWebpDataUri(
        context: Context,
        imageFile: File,
        maxRawBytes: Int
    ): String? {
        return try {
            if (!imageFile.exists() || imageFile.length() <= 0L) return null
            if (imageFile.length() <= maxRawBytes && imageFile.extension.equals("webp", ignoreCase = true)) {
                val encoded = Base64.encodeToString(imageFile.readBytes(), Base64.NO_WRAP)
                return "data:image/webp;base64,$encoded"
            }
            val bitmap = BitmapFactory.decodeFile(imageFile.absolutePath) ?: return null
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            var dim = MAX_IMAGE_DIMENSION.coerceAtMost(960)
            var quality = 76
            var currentBitmap = scaleBitmapDown(bitmap, dim)
            var bestBytes: ByteArray? = null

            repeat(7) {
                val baos = ByteArrayOutputStream()
                currentBitmap.compress(format, quality, baos)
                val arr = baos.toByteArray()
                bestBytes = arr
                if (arr.size <= maxRawBytes) {
                    val encoded = Base64.encodeToString(arr, Base64.NO_WRAP)
                    if (currentBitmap != bitmap && !currentBitmap.isRecycled) currentBitmap.recycle()
                    if (!bitmap.isRecycled) bitmap.recycle()
                    return "data:image/webp;base64,$encoded"
                }
                dim = (dim * 0.70f).toInt().coerceAtLeast(280)
                quality = (quality - 10).coerceAtLeast(24)
                val nextBitmap = scaleBitmapDown(bitmap, dim)
                if (nextBitmap != currentBitmap && currentBitmap != bitmap && !currentBitmap.isRecycled) {
                    currentBitmap.recycle()
                }
                currentBitmap = nextBitmap
            }
            if (currentBitmap != bitmap && !currentBitmap.isRecycled) currentBitmap.recycle()
            if (!bitmap.isRecycled) bitmap.recycle()

            val finalBytes = bestBytes
            if (finalBytes != null && finalBytes.size <= maxRawBytes + 20_000) {
                "data:image/webp;base64,${Base64.encodeToString(finalBytes, Base64.NO_WRAP)}"
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed encoding compact WebP data URI", e)
            null
        }
    }

    /**
     * Compresses an image URI to a resized WebP file (<= 1280px).
     */
    fun compressImageToWebpFile(
        context: Context,
        sourceUri: Uri,
        maxDimension: Int = MAX_IMAGE_DIMENSION,
        quality: Int = WEBP_IMAGE_QUALITY
    ): File? {
        return try {
            val resolver = context.contentResolver
            val isLocalPath = (sourceUri.scheme == "file" || (sourceUri.scheme == null && sourceUri.path?.startsWith("/") == true)) &&
                !sourceUri.path.isNullOrBlank()
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (isLocalPath) {
                BitmapFactory.decodeFile(sourceUri.path, boundsOptions)
            } else {
                resolver.openInputStream(sourceUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOptions)
                }
            }
            val origW = boundsOptions.outWidth
            val origH = boundsOptions.outHeight
            if (origW <= 0 || origH <= 0) return null

            var sampleSize = 1
            while (origW / sampleSize > maxDimension || origH / sampleSize > maxDimension) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = if (isLocalPath) {
                BitmapFactory.decodeFile(sourceUri.path, decodeOptions)
            } else {
                resolver.openInputStream(sourceUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOptions)
                }
            } ?: return null

            val orientation = try {
                if (isLocalPath) {
                    ExifInterface(sourceUri.path!!).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } else {
                    resolver.openInputStream(sourceUri)?.use { stream ->
                        ExifInterface(stream).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL
                        )
                    } ?: ExifInterface.ORIENTATION_NORMAL
                }
            } catch (_: Exception) {
                ExifInterface.ORIENTATION_NORMAL
            }

            val rotated = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> rotateBitmap(decoded, 90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> rotateBitmap(decoded, 180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> rotateBitmap(decoded, 270f)
                else -> decoded
            }
            val scaled = scaleBitmapDown(rotated, maxDimension)
            val outDir = File(context.cacheDir, "compressed_webp").apply { if (!exists()) mkdirs() }
            val outFile = File(outDir, "img_${UUID.randomUUID()}.webp")

            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            FileOutputStream(outFile).use { fos ->
                scaled.compress(format, quality, fos)
                fos.flush()
            }

            if (rotated != decoded && !decoded.isRecycled) decoded.recycle()
            if (scaled != rotated && !rotated.isRecycled) rotated.recycle()
            if (!scaled.isRecycled) scaled.recycle()

            if (outFile.exists() && outFile.length() > 0L) outFile else null
        } catch (e: Exception) {
            Log.e(TAG, "Failed compressing image to WebP", e)
            null
        }
    }

    /**
     * Transcodes video to <= 720p H.264/AAC MP4 using Media3 Transformer.
     * Falls back to staged source file if device codecs fail so user upload still proceeds cleanly.
     */
    @OptIn(UnstableApi::class)
    suspend fun compressVideoTo720pFile(context: Context, sourceUri: Uri): File? {
        val outDir = File(context.cacheDir, "compressed_videos").apply { if (!exists()) mkdirs() }
        val outputFile = File(outDir, "vid720_${UUID.randomUUID()}.mp4")
        val sourceLocal = uriToUploadableFile(context, sourceUri, "src_${UUID.randomUUID()}.mp4")
            ?: return null

        val transformed = withTimeoutOrNull(90_000L) {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine<Boolean> { cont ->
                    try {
                        val transformer = Transformer.Builder(context)
                            .setVideoMimeType(MimeTypes.VIDEO_H264)
                            .setAudioMimeType(MimeTypes.AUDIO_AAC)
                            .addListener(object : Transformer.Listener {
                                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                    if (cont.isActive) cont.resume(true)
                                }

                                override fun onError(
                                    composition: Composition,
                                    exportResult: ExportResult,
                                    exportException: ExportException
                                ) {
                                    Log.w(TAG, "Media3 720p compression failed, using original: ${exportException.message}")
                                    if (cont.isActive) cont.resume(false)
                                }
                            })
                            .build()

                        val editedItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(sourceLocal)))
                            .setEffects(
                                Effects(
                                    emptyList(),
                                    listOf(Presentation.createForHeight(720))
                                )
                            )
                            .build()

                        transformer.start(editedItem, outputFile.absolutePath)
                        cont.invokeOnCancellation {
                            Handler(Looper.getMainLooper()).post {
                                try {
                                    transformer.cancel()
                                } catch (_: Exception) {}
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Transformer setup unavailable (${e.message}), using original")
                        if (cont.isActive) cont.resume(false)
                    }
                }
            }
        } ?: false

        return if (transformed && outputFile.exists() && outputFile.length() > 0L) {
            sourceLocal.delete()
            outputFile
        } else {
            if (outputFile.exists()) outputFile.delete()
            sourceLocal
        }
    }

    /**
     * Resolves any video source (`http/https`, `file://`, `content://`, or legacy `fbmedia://<id>`)
     * into a playable URI for Media3 ExoPlayer.
     */
    suspend fun resolvePlayableVideoUri(
        context: Context,
        rawSource: String,
        firestoreService: FirestoreService = FirestoreService.getInstance(context)
    ): String = withContext(Dispatchers.IO) {
        val trimmed = rawSource.trim()
        if (trimmed.isBlank()) return@withContext ""
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return@withContext trimmed
        }
        if (trimmed.startsWith("content://", ignoreCase = true)) {
            return@withContext trimmed
        }
        if (trimmed.startsWith("file://", ignoreCase = true)) {
            val path = Uri.parse(trimmed).path
            return@withContext if (!path.isNullOrBlank() && File(path).exists()) trimmed else ""
        }
        if (trimmed.startsWith(FBMEDIA_SCHEME_PREFIX, ignoreCase = true)) {
            val mediaId = trimmed.removePrefix(FBMEDIA_SCHEME_PREFIX).trim()
            if (mediaId.isBlank()) return@withContext ""
            val cachedFile = getCachedMediaFile(context, mediaId)
            if (cachedFile.exists() && cachedFile.length() > 0L) {
                return@withContext Uri.fromFile(cachedFile).toString()
            }
            val bytes = firestoreService.downloadMediaBlobBytes(mediaId) ?: return@withContext ""
            return@withContext try {
                cachedFile.parentFile?.mkdirs()
                FileOutputStream(cachedFile).use { out ->
                    out.write(bytes)
                    out.flush()
                }
                Uri.fromFile(cachedFile).toString()
            } catch (e: Exception) {
                Log.e(TAG, "Failed writing downloaded legacy video cache for $mediaId", e)
                ""
            }
        }
        trimmed
    }

    private fun getCachedMediaFile(context: Context, mediaId: String): File {
        val safeId = mediaId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val dir = File(context.cacheDir, "fbmedia_cache").apply {
            if (!exists()) mkdirs()
        }
        return File(dir, "$safeId.mp4")
    }

    suspend fun extractVideoThumbnailDataUri(context: Context, rawUri: String): String =
        withContext(Dispatchers.IO) {
            val file = extractVideoThumbnailFile(context, rawUri)
            if (file != null) Uri.fromFile(file).toString() else ""
        }

    fun extractVideoThumbnailFile(context: Context, rawUri: String): File? {
        val source = if (rawUri.startsWith(FBMEDIA_SCHEME_PREFIX, ignoreCase = true)) {
            val mediaId = rawUri.removePrefix(FBMEDIA_SCHEME_PREFIX).trim()
            val cached = getCachedMediaFile(context, mediaId)
            if (cached.exists()) Uri.fromFile(cached).toString() else ""
        } else {
            rawUri
        }
        if (source.isBlank()) return null

        val retriever = MediaMetadataRetriever()
        return try {
            val uri = Uri.parse(source)
            when {
                source.startsWith("file://") -> {
                    val path = uri.path
                    if (!path.isNullOrBlank() && File(path).exists()) {
                        retriever.setDataSource(path)
                    } else {
                        retriever.setDataSource(context, uri)
                    }
                }
                source.startsWith("content://") -> retriever.setDataSource(context, uri)
                source.startsWith("http://") || source.startsWith("https://") -> retriever.setDataSource(source, HashMap())
                File(source).exists() -> retriever.setDataSource(source)
                else -> return null
            }

            val rawFrame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
                ?: return null

            val scaled = scaleBitmapDown(rawFrame, MAX_THUMB_DIMENSION)
            val outDir = File(context.cacheDir, "compressed_webp").apply { if (!exists()) mkdirs() }
            val thumbFile = File(outDir, "thumb_${UUID.randomUUID()}.webp")
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            FileOutputStream(thumbFile).use { out ->
                scaled.compress(format, 78, out)
                out.flush()
            }
            if (scaled != rawFrame && !rawFrame.isRecycled) rawFrame.recycle()
            if (!scaled.isRecycled) scaled.recycle()
            if (thumbFile.exists() && thumbFile.length() > 0L) thumbFile else null
        } catch (e: Exception) {
            Log.w(TAG, "Could not extract video frame for $source: ${e.message}")
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {}
        }
    }

    private fun decodeDataUriToWebpFile(context: Context, dataUri: String): File? {
        return try {
            val comma = dataUri.indexOf(',')
            if (comma == -1) return null
            val bytes = Base64.decode(dataUri.substring(comma + 1), Base64.DEFAULT)
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val scaled = scaleBitmapDown(bitmap, MAX_IMAGE_DIMENSION)
            val outDir = File(context.cacheDir, "compressed_webp").apply { if (!exists()) mkdirs() }
            val outFile = File(outDir, "img_${UUID.randomUUID()}.webp")
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            FileOutputStream(outFile).use { fos ->
                scaled.compress(format, WEBP_IMAGE_QUALITY, fos)
                fos.flush()
            }
            if (scaled != bitmap && !bitmap.isRecycled) bitmap.recycle()
            if (!scaled.isRecycled) scaled.recycle()
            if (outFile.exists() && outFile.length() > 0L) outFile else null
        } catch (e: Exception) {
            Log.e(TAG, "Failed decoding data URI to WebP file", e)
            null
        }
    }

    private fun uriToUploadableFile(context: Context, uri: Uri, filename: String): File? {
        return try {
            val isLocalPath = (uri.scheme == "file" || (uri.scheme == null && uri.path?.startsWith("/") == true)) &&
                !uri.path.isNullOrBlank()
            if (isLocalPath) {
                val f = File(uri.path!!)
                if (f.exists() && f.length() > 0L) return f
            }
            val dir = File(context.cacheDir, "upload_staging").apply { if (!exists()) mkdirs() }
            val dest = File(dir, filename)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                    output.flush()
                }
            } ?: return null
            if (dest.exists() && dest.length() > 0L) dest else null
        } catch (e: Exception) {
            Log.e(TAG, "Failed staging URI $uri", e)
            null
        }
    }

    private fun copyVideoToAppStorage(context: Context, sourceUri: Uri): String? {
        return try {
            if ((sourceUri.scheme == "file" || (sourceUri.scheme == null && sourceUri.path?.startsWith("/") == true))) {
                val existingPath = sourceUri.path
                if (!existingPath.isNullOrBlank() && File(existingPath).exists()) {
                    return Uri.fromFile(File(existingPath)).toString()
                }
            }
            val mediaDir = File(context.filesDir, "post_media").apply {
                if (!exists()) mkdirs()
            }
            val destFile = File(mediaDir, "vid_${UUID.randomUUID()}.mp4")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                    output.flush()
                }
            } ?: return null
            Uri.fromFile(destFile).toString()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to copy video to app storage", e)
            null
        }
    }

    private fun copyImageFallbackToAppStorage(context: Context, sourceUri: Uri): String? {
        return try {
            val mediaDir = File(context.filesDir, "post_media").apply {
                if (!exists()) mkdirs()
            }
            val destFile = File(mediaDir, "img_${UUID.randomUUID()}.webp")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 8 * 1024)
                    output.flush()
                }
            } ?: return null
            Uri.fromFile(destFile).toString()
        } catch (e: Exception) {
            Log.e(TAG, "Failed fallback image copy", e)
            null
        }
    }

    private fun scaleBitmapDown(bitmap: Bitmap, maxDim: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDim && height <= maxDim) return bitmap
        val ratio = minOf(maxDim.toFloat() / width, maxDim.toFloat() / height)
        val newW = (width * ratio).toInt().coerceAtLeast(1)
        val newH = (height * ratio).toInt().coerceAtLeast(1)
        return try {
            Bitmap.createScaledBitmap(bitmap, newW, newH, true)
        } catch (_: Exception) {
            bitmap
        }
    }

    private fun rotateBitmap(bitmap: Bitmap, degrees: Float): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees) }
        return try {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (_: Exception) {
            bitmap
        }
    }
}
