package com.example.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.local.AppDatabase
import com.example.service.FirestoreService
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * WorkManager CoroutineWorker responsible for deleting ephemeral messages older than 24 hours
 * (as well as expired TTL, self-destructed, burn-on-read messages, and expired 24h stories)
 * from both Cloud Firestore and the local Room database.
 */
class EphemeralMessageCleanupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val now = System.currentTimeMillis()
            val cutoff24h = now - MESSAGE_MAX_AGE_MS
            val db = AppDatabase.getDatabase(applicationContext)

            val deletedByExpiryOrRule = db.messageDao().purgeExpiredMessages(now)
            val deletedOlderThan24h = db.messageDao().deleteMessagesOlderThan(cutoff24h)
            val deletedRoomMessages = deletedByExpiryOrRule + deletedOlderThan24h

            val uid = try {
                Firebase.auth.currentUser?.uid
            } catch (_: Exception) {
                null
            }
            val deletedFirestoreMessages = if (!uid.isNullOrBlank()) {
                try {
                    FirestoreService.getInstance(applicationContext)
                        .purgeExpiredFirestoreMessages(uid, now)
                        .getOrDefault(0)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    0
                }
            } else {
                0
            }

            val deletedMessages = deletedRoomMessages + deletedFirestoreMessages
            val deletedStories = db.socialFeedDao().purgeExpiredStories(now)
            val totalDeleted = deletedMessages + deletedStories

            Log.d(
                LOG_TAG,
                "Ephemeral cleanup completed: roomMessages=$deletedRoomMessages, firestoreMessages=$deletedFirestoreMessages, stories=$deletedStories"
            )

            Result.success(
                workDataOf(
                    KEY_DELETED_MESSAGES_COUNT to deletedMessages,
                    KEY_DELETED_FIRESTORE_MESSAGES_COUNT to deletedFirestoreMessages,
                    KEY_DELETED_STORIES_COUNT to deletedStories,
                    KEY_TOTAL_DELETED_COUNT to totalDeleted,
                    KEY_CLEANUP_TIMESTAMP to now
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Ephemeral cleanup failed on attempt $runAttemptCount", e)
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                Result.retry()
            } else {
                Result.failure(
                    workDataOf(KEY_ERROR_MESSAGE to (e.message ?: "Cleanup failed"))
                )
            }
        }
    }

    companion object {
        const val WORK_NAME_PERIODIC = "ephemeral_message_24h_cleanup_periodic"
        const val WORK_NAME_IMMEDIATE = "ephemeral_message_24h_cleanup_immediate"
        const val TAG = "ephemeral_cleanup_worker"
        private const val LOG_TAG = "EphemeralCleanupWorker"

        const val MESSAGE_MAX_AGE_MS = 24L * 60L * 60L * 1000L
        private const val MAX_RETRY_ATTEMPTS = 3

        const val KEY_DELETED_MESSAGES_COUNT = "deleted_messages_count"
        const val KEY_DELETED_FIRESTORE_MESSAGES_COUNT = "deleted_firestore_messages_count"
        const val KEY_DELETED_STORIES_COUNT = "deleted_stories_count"
        const val KEY_TOTAL_DELETED_COUNT = "total_deleted_count"
        const val KEY_CLEANUP_TIMESTAMP = "cleanup_timestamp"
        const val KEY_ERROR_MESSAGE = "error_message"
    }
}
