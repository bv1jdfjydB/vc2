package com.example.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object BackgroundNotificationScheduler {

    fun enqueueFcmPush(context: Context, payload: Map<String, String>) {
        val dataBuilder = Data.Builder()
            .putString(BackgroundNotificationWorker.KEY_MODE, BackgroundNotificationWorker.MODE_FCM_PUSH)

        val keysToCopy = listOf(
            BackgroundNotificationWorker.KEY_TYPE,
            BackgroundNotificationWorker.KEY_MESSAGE_ID,
            BackgroundNotificationWorker.KEY_SENDER_ID,
            BackgroundNotificationWorker.KEY_SENDER_NAME,
            BackgroundNotificationWorker.KEY_PREVIEW,
            BackgroundNotificationWorker.KEY_MEDIA_TYPE,
            BackgroundNotificationWorker.KEY_REQUEST_ID,
            BackgroundNotificationWorker.KEY_CALL_ID,
            BackgroundNotificationWorker.KEY_CHANNEL_ID,
            BackgroundNotificationWorker.KEY_CALLER_ID,
            BackgroundNotificationWorker.KEY_CALLER_NAME,
            BackgroundNotificationWorker.KEY_CALLER_AVATAR,
            BackgroundNotificationWorker.KEY_NOTIFICATION_ID,
            BackgroundNotificationWorker.KEY_ACTOR_ID,
            BackgroundNotificationWorker.KEY_ACTOR_NAME,
            BackgroundNotificationWorker.KEY_ACTOR_AVATAR,
            BackgroundNotificationWorker.KEY_RELATED_POST_ID,
            BackgroundNotificationWorker.KEY_RELATED_GROUP_ID,
            BackgroundNotificationWorker.KEY_TITLE,
            BackgroundNotificationWorker.KEY_BODY,
            BackgroundNotificationWorker.KEY_EVENT_ID
        )
        keysToCopy.forEach { key ->
            payload[key]?.let { dataBuilder.putString(key, it) }
        }

        val request = OneTimeWorkRequestBuilder<BackgroundNotificationWorker>()
            .setInputData(dataBuilder.build())
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .addTag(BackgroundNotificationWorker.TAG)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueue(request)
    }

    fun schedulePeriodicSync(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val input = Data.Builder()
            .putString(BackgroundNotificationWorker.KEY_MODE, BackgroundNotificationWorker.MODE_PERIODIC_SYNC)
            .build()

        val request = PeriodicWorkRequestBuilder<BackgroundNotificationWorker>(
            15L, TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .setInputData(input)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
            .addTag(BackgroundNotificationWorker.TAG)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            BackgroundNotificationWorker.WORK_NAME_PERIODIC,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun triggerImmediateSync(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val input = Data.Builder()
            .putString(BackgroundNotificationWorker.KEY_MODE, BackgroundNotificationWorker.MODE_PERIODIC_SYNC)
            .build()

        val request = OneTimeWorkRequestBuilder<BackgroundNotificationWorker>()
            .setConstraints(constraints)
            .setInputData(input)
            .addTag(BackgroundNotificationWorker.TAG)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            BackgroundNotificationWorker.WORK_NAME_IMMEDIATE,
            ExistingWorkPolicy.KEEP,
            request
        )
    }
}
