package com.example.service

import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.storage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.UUID

/**
 * Handles binary media uploads to Firebase Cloud Storage (voice notes, WebP images, 720p videos, avatars)
 * with upload progress tracking and authenticated owner-scoped paths matching storage.rules.
 */
object FirebaseStorageService {
    private const val TAG = "FirebaseStorageService"

    private fun sanitizeSegment(raw: String, fallback: String = "item"): String {
        return raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .take(96)
            .ifBlank { fallback }
    }

    suspend fun uploadVoiceMessage(
        file: File,
        conversationId: String,
        messageId: String,
        onProgress: (Float) -> Unit = {}
    ): Result<String> {
        val uid = Firebase.auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول لرفع الرسالة الصوتية."))
        if (!file.exists() || file.length() <= 0L) {
            return Result.failure(IllegalArgumentException("ملف الصوت غير موجود أو فارغ."))
        }

        val safeConv = sanitizeSegment(conversationId, "general")
        val safeMsg = sanitizeSegment(messageId, UUID.randomUUID().toString())
        val path = "voice_messages/$uid/$safeConv/$safeMsg.m4a"

        return uploadFileToPath(
            file = file,
            storagePath = path,
            contentType = "audio/mp4",
            onProgress = onProgress
        )
    }

    suspend fun uploadPostImage(
        file: File,
        postId: String,
        isThumbnail: Boolean = false,
        onProgress: (Float) -> Unit = {}
    ): Result<String> {
        val uid = Firebase.auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول لرفع الصورة."))
        val safePost = sanitizeSegment(postId, UUID.randomUUID().toString())
        val suffix = if (isThumbnail) "thumb" else "img"
        val path = "posts/$uid/$safePost/${suffix}_${System.currentTimeMillis()}.webp"
        return uploadFileToPath(
            file = file,
            storagePath = path,
            contentType = "image/webp",
            onProgress = onProgress
        )
    }

    suspend fun uploadPostVideo(
        file: File,
        postId: String,
        onProgress: (Float) -> Unit = {}
    ): Result<String> {
        val uid = Firebase.auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول لرفع الفيديو."))
        val safePost = sanitizeSegment(postId, UUID.randomUUID().toString())
        val path = "posts/$uid/$safePost/vid_${System.currentTimeMillis()}.mp4"
        return uploadFileToPath(
            file = file,
            storagePath = path,
            contentType = "video/mp4",
            onProgress = onProgress
        )
    }

    suspend fun uploadPostVoice(
        file: File,
        postId: String,
        onProgress: (Float) -> Unit = {}
    ): Result<String> {
        val uid = Firebase.auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول لرفع المنشور الصوتي."))
        val safePost = sanitizeSegment(postId, UUID.randomUUID().toString())
        val path = "posts/$uid/$safePost/voice_${System.currentTimeMillis()}.m4a"
        return uploadFileToPath(
            file = file,
            storagePath = path,
            contentType = "audio/mp4",
            onProgress = onProgress
        )
    }

    suspend fun uploadStoryMedia(
        file: File,
        storyId: String,
        isVideo: Boolean,
        onProgress: (Float) -> Unit = {}
    ): Result<String> {
        val uid = Firebase.auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول لرفع القصة."))
        val safeStory = sanitizeSegment(storyId, UUID.randomUUID().toString())
        val ext = if (isVideo) "mp4" else "webp"
        val mime = if (isVideo) "video/mp4" else "image/webp"
        val path = "stories/$uid/$safeStory/${System.currentTimeMillis()}.$ext"
        return uploadFileToPath(
            file = file,
            storagePath = path,
            contentType = mime,
            onProgress = onProgress
        )
    }

    suspend fun uploadChatMedia(
        file: File,
        conversationId: String,
        mediaId: String,
        isVideo: Boolean,
        onProgress: (Float) -> Unit = {}
    ): Result<String> {
        val uid = Firebase.auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول لرفع الوسائط."))
        val safeConv = sanitizeSegment(conversationId, "general")
        val safeMedia = sanitizeSegment(mediaId, UUID.randomUUID().toString())
        val ext = if (isVideo) "mp4" else "webp"
        val mime = if (isVideo) "video/mp4" else "image/webp"
        val path = "chat_media/$uid/$safeConv/${safeMedia}_${System.currentTimeMillis()}.$ext"
        return uploadFileToPath(
            file = file,
            storagePath = path,
            contentType = mime,
            onProgress = onProgress
        )
    }

    suspend fun uploadAvatarImage(
        file: File,
        onProgress: (Float) -> Unit = {}
    ): Result<String> {
        val uid = Firebase.auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول لتحديث الصورة الشخصية."))
        val path = "avatars/$uid/avatar_${System.currentTimeMillis()}.webp"
        return uploadFileToPath(
            file = file,
            storagePath = path,
            contentType = "image/webp",
            onProgress = onProgress
        )
    }

    suspend fun uploadFileToPath(
        file: File,
        storagePath: String,
        contentType: String,
        onProgress: (Float) -> Unit = {}
    ): Result<String> {
        if (!file.exists() || file.length() <= 0L) {
            return Result.failure(IllegalArgumentException("الملف المطلوب رفعه غير صالح."))
        }
        return try {
            val ref = Firebase.storage.reference.child(storagePath)
            val metadata = StorageMetadata.Builder()
                .setContentType(contentType)
                .build()
            val uploadTask = ref.putFile(Uri.fromFile(file), metadata)
            uploadTask.addOnProgressListener { snapshot ->
                val total = snapshot.totalByteCount
                if (total > 0L) {
                    onProgress((snapshot.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                }
            }
            uploadTask.await()
            val downloadUrl = ref.downloadUrl.await().toString()
            onProgress(1f)
            Result.success(downloadUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase Storage upload failed at $storagePath", e)
            Result.failure(e)
        }
    }
}
