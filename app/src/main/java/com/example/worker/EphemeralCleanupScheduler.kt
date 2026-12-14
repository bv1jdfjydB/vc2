package com.example.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.Operation
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkRequest
import kotlinx.coroutines.flow.Flow
import java.util.concurrent.TimeUnit

/**
 * Schedules and triggers WorkManager background cleanup for 24-hour ephemeral messages.
 */
object EphemeralCleanupScheduler {

    private const val PERIODIC_INTERVAL_HOURS = 1L
    private const val FLEX_INTERVAL_MINUTES = 15L

    fun schedulePeriodicCleanup(context: Context) {
        val periodicRequest = PeriodicWorkRequestBuilder<EphemeralMessageCleanupWorker>(
            PERIODIC_INTERVAL_HOURS,
            TimeUnit.HOURS,
            FLEX_INTERVAL_MINUTES,
            TimeUnit.MINUTES
        )
            .addTag(EphemeralMessageCleanupWorker.TAG)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                WorkRequest.MIN_BACKOFF_MILLIS,
                TimeUnit.MILLISECONDS
            )
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            EphemeralMessageCleanupWorker.WORK_NAME_PERIODIC,
            ExistingPeriodicWorkPolicy.KEEP,
            periodicRequest
        )
    }

    fun triggerImmediateCleanup(context: Context): Operation {
        val immediateRequest = OneTimeWorkRequestBuilder<EphemeralMessageCleanupWorker>()
            .addTag(EphemeralMessageCleanupWorker.TAG)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                WorkRequest.MIN_BACKOFF_MILLIS,
                TimeUnit.MILLISECONDS
            )
            .build()

        return WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            EphemeralMessageCleanupWorker.WORK_NAME_IMMEDIATE,
            ExistingWorkPolicy.REPLACE,
            immediateRequest
        )
    }

    fun observePeriodicWorkInfos(context: Context): Flow<List<WorkInfo>> {
        return WorkManager.getInstance(context.applicationContext)
            .getWorkInfosForUniqueWorkFlow(EphemeralMessageCleanupWorker.WORK_NAME_PERIODIC)
    }

    fun observeImmediateWorkInfos(context: Context): Flow<List<WorkInfo>> {
        return WorkManager.getInstance(context.applicationContext)
            .getWorkInfosForUniqueWorkFlow(EphemeralMessageCleanupWorker.WORK_NAME_IMMEDIATE)
    }
}
