package com.example.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.local.AppDatabase
import com.example.data.local.entities.EphemeralMessageEntity
import com.example.data.local.entities.SocialPostEntity
import com.example.data.local.entities.StoryEntity
import com.example.service.FirestoreService
import com.example.util.CryptoEncryptionManager
import com.example.util.PostMediaHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Drains the Room pending_operations queue once network connectivity is restored.
 * Uploads queued chat media, voice notes, posts, reels, and stories via Firebase Storage
 * with automatic Free Cloud Firestore fallback.
 */
class PendingSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val uid = Firebase.auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            Log.d(TAG, "No authenticated user; deferring pending sync.")
            return Result.retry()
        }

        val db = AppDatabase.getDatabase(applicationContext)
        val pendingDao = db.pendingOperationDao()
        val messageDao = db.messageDao()
        val feedDao = db.socialFeedDao()
        val firestore = FirestoreService.getInstance(applicationContext)

        val operations = pendingDao.getAllPending()
        if (operations.isEmpty()) return Result.success()

        var anyRetryNeeded = false

        for (op in operations) {
            try {
                val payload = JSONObject(op.payloadJson)
                when (op.operationType) {
                    OP_CHAT_TEXT -> {
                        val messageId = payload.optString("messageId")
                        val localMsg = messageDao.getMessageById(messageId)
                        if (localMsg == null) {
                            pendingDao.deleteById(op.id)
                            continue
                        }
                        val sendRes = firestore.sendMessage(localMsg)
                        if (sendRes.isSuccess) {
                            pendingDao.deleteById(op.id)
                        } else {
                            throw sendRes.exceptionOrNull() ?: IllegalStateException("Firestore sendMessage failed")
                        }
                    }

                    OP_CHAT_MEDIA -> {
                        val messageId = payload.optString("messageId")
                        val receiverId = payload.optString("receiverId")
                        val rawUri = payload.optString("rawUri")
                        val mediaType = payload.optString("mediaType", "IMAGE")
                        val convId = listOf(uid, receiverId).sorted().joinToString("_")

                        val uploadedUrl = PostMediaHelper.compressAndUploadChatMedia(
                            context = applicationContext,
                            rawMediaUri = rawUri,
                            conversationId = convId,
                            mediaId = messageId,
                            isVideoHint = mediaType.equals("VIDEO", ignoreCase = true)
                        ).getOrThrow()

                        val existing = messageDao.getMessageById(messageId)
                        val updatedMsg = if (existing != null) {
                            existing.copy(content = uploadedUrl, isEncrypted = false)
                        } else {
                            val now = payload.optLong("createdAt", System.currentTimeMillis())
                            val ttlHours = payload.optInt("ttlHours", 24)
                            val isBurn = payload.optBoolean("isBurnOnRead", false)
                            val countdown = payload.optInt("countdownSeconds", 5)
                            EphemeralMessageEntity(
                                id = messageId,
                                senderId = uid,
                                senderName = payload.optString("senderName", "مستخدم litpro"),
                                receiverId = receiverId,
                                content = uploadedUrl,
                                mediaType = if (isBurn) "BURN_ON_READ" else mediaType,
                                createdAt = now,
                                expiresAt = now + ttlHours * 3_600_000L,
                                isBurnOnRead = isBurn,
                                burnCountdownSeconds = countdown,
                                isEncrypted = false,
                                encryptionAlgorithm = "AES-GCM-256-KEYSTORE"
                            )
                        }
                        messageDao.insertMessage(updatedMsg)
                        firestore.sendMessage(updatedMsg).getOrThrow()
                        pendingDao.deleteById(op.id)
                    }

                    OP_CHAT_VOICE -> {
                        val messageId = payload.optString("messageId")
                        val filePath = payload.optString("filePath")
                        val receiverId = payload.optString("receiverId")
                        val senderName = payload.optString("senderName", "مستخدم litpro")
                        val durationMs = payload.optLong("durationMs", 1000L)
                        val waveformArr = payload.optJSONArray("waveform") ?: JSONArray()
                        val waveform = List(waveformArr.length()) { i -> waveformArr.optInt(i, 25) }
                        val ttlHours = payload.optInt("ttlHours", 24)
                        val isBurnOnRead = payload.optBoolean("isBurnOnRead", false)
                        val countdown = payload.optInt("countdownSeconds", 5)
                        val now = payload.optLong("createdAt", System.currentTimeMillis())

                        val file = File(filePath)
                        if (!file.exists() || file.length() <= 0L) {
                            // Local temp file missing and already non-recoverable
                            pendingDao.deleteById(op.id)
                            continue
                        }

                        val convId = listOf(uid, receiverId).sorted().joinToString("_")
                        val voicePayload = PostMediaHelper.uploadVoiceMessageWithFallback(
                            context = applicationContext,
                            file = file,
                            conversationId = convId,
                            messageId = messageId,
                            durationMs = durationMs,
                            firestoreService = firestore
                        ).getOrThrow()

                        val msg = EphemeralMessageEntity(
                            id = messageId,
                            senderId = uid,
                            senderName = senderName,
                            receiverId = receiverId,
                            content = voicePayload.contentPayload,
                            mediaType = "VOICE",
                            createdAt = now,
                            expiresAt = now + ttlHours * 3_600_000L,
                            isBurnOnRead = isBurnOnRead,
                            burnCountdownSeconds = countdown,
                            isEncrypted = false,
                            encryptionAlgorithm = "AES-GCM-256-KEYSTORE",
                            audioUrl = voicePayload.audioUrl,
                            durationMs = durationMs,
                            waveform = EphemeralMessageEntity.serializeWaveformJson(waveform)
                        )
                        messageDao.insertMessage(msg)
                        firestore.sendMessage(msg).getOrThrow()
                        file.delete()
                        pendingDao.deleteById(op.id)
                    }

                    OP_POST, OP_REEL -> {
                        val postId = payload.optString("postId")
                        val rawMediaUri = payload.optString("rawMediaUri")
                        val rawAudioUri = payload.optString("rawAudioUri")
                        val existingPost = feedDao.getPostById(postId)
                        if (existingPost == null) {
                            pendingDao.deleteById(op.id)
                            continue
                        }
                        var updatedPost = if (rawMediaUri.isNotBlank()) {
                            val uploaded = PostMediaHelper.compressAndUploadPostMedia(
                                context = applicationContext,
                                rawMediaUri = rawMediaUri,
                                postId = postId
                            ).getOrThrow()
                            existingPost.copy(
                                imageUrl = uploaded.imageUrl.ifBlank { existingPost.imageUrl },
                                videoUrl = uploaded.videoUrl.ifBlank { existingPost.videoUrl },
                                thumbnailUrl = uploaded.thumbnailUrl.ifBlank { existingPost.thumbnailUrl }
                            )
                        } else {
                            existingPost
                        }
                        if (rawAudioUri.isNotBlank() &&
                            !rawAudioUri.startsWith("http://", ignoreCase = true) &&
                            !rawAudioUri.startsWith("https://", ignoreCase = true) &&
                            !rawAudioUri.startsWith("data:audio/", ignoreCase = true) &&
                            !rawAudioUri.startsWith(PostMediaHelper.FBMEDIA_SCHEME_PREFIX, ignoreCase = true)
                        ) {
                            val audioPath = android.net.Uri.parse(rawAudioUri).path ?: rawAudioUri
                            val audioFile = File(audioPath)
                            if (audioFile.exists() && audioFile.length() > 0L) {
                                val remoteAudioUrl = PostMediaHelper.uploadVoicePostWithFallback(
                                    context = applicationContext,
                                    file = audioFile,
                                    postId = postId,
                                    durationSeconds = updatedPost.voiceDurationSeconds,
                                    firestoreService = firestore
                                ).getOrThrow()
                                updatedPost = updatedPost.copy(audioUrl = remoteAudioUrl)
                            }
                        }
                        feedDao.insertPost(updatedPost)
                        firestore.savePost(updatedPost).getOrThrow()
                        pendingDao.deleteById(op.id)
                    }

                    OP_STORY -> {
                        val storyId = payload.optString("storyId")
                        val rawMediaUri = payload.optString("rawMediaUri")
                        val remoteMediaUrl = if (rawMediaUri.isNotBlank()) {
                            PostMediaHelper.compressAndUploadStoryMedia(
                                context = applicationContext,
                                rawMediaUri = rawMediaUri,
                                storyId = storyId
                            ).getOrThrow()
                        } else {
                            ""
                        }
                        val story = StoryEntity(
                            id = storyId,
                            authorId = uid,
                            authorName = payload.optString("authorName", "مستخدم litpro"),
                            authorAvatar = payload.optString("authorAvatar", ""),
                            mediaUrl = remoteMediaUrl,
                            caption = payload.optString("caption", ""),
                            isBusiness = payload.optBoolean("isBusiness", false),
                            createdAt = payload.optLong("createdAt", System.currentTimeMillis()),
                            expiresAt = payload.optLong("expiresAt", System.currentTimeMillis() + 86_400_000L),
                            filterId = payload.optString("filterId", "NONE"),
                            musicTitle = payload.optString("musicTitle", ""),
                            musicArtist = payload.optString("musicArtist", ""),
                            musicUri = payload.optString("musicUri", ""),
                            musicStartMs = payload.optLong("musicStartMs", 0L),
                            showMusicSticker = payload.optBoolean("showMusicSticker", true),
                            showMusicLyrics = payload.optBoolean("showMusicLyrics", false),
                            musicLyrics = payload.optString("musicLyrics", ""),
                            musicPosX = payload.optDouble("musicPosX", 0.5).toFloat(),
                            musicPosY = payload.optDouble("musicPosY", 0.78).toFloat(),
                            fontStyleId = payload.optString("fontStyleId", "CLASSIC")
                        )
                        feedDao.insertStory(story)
                        firestore.saveStory(story).getOrThrow()
                        pendingDao.deleteById(op.id)
                    }

                    else -> pendingDao.deleteById(op.id)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Pending op ${op.id} (${op.operationType}) attempt ${op.attempts + 1} failed", e)
                if (op.attempts >= MAX_RETRY_ATTEMPTS) {
                    pendingDao.deleteById(op.id)
                    CryptoEncryptionManager.reportError("تعذر إرسال أحد العناصر المعلقة بعد عدة محاولات")
                } else {
                    pendingDao.markAttemptFailed(op.id, e.localizedMessage ?: "Network sync failed")
                    anyRetryNeeded = true
                }
            }
        }

        return if (anyRetryNeeded) Result.retry() else Result.success()
    }

    companion object {
        private const val TAG = "PendingSyncWorker"
        private const val MAX_RETRY_ATTEMPTS = 8
        const val OP_CHAT_TEXT = "CHAT_TEXT"
        const val OP_CHAT_MEDIA = "CHAT_MEDIA"
        const val OP_CHAT_VOICE = "CHAT_VOICE"
        const val OP_POST = "POST"
        const val OP_REEL = "REEL"
        const val OP_STORY = "STORY"
    }
}
