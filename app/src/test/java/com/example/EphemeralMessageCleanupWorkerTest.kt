package com.example

import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.data.local.AppDatabase
import com.example.data.local.entities.EphemeralMessageEntity
import com.example.worker.EphemeralCleanupScheduler
import com.example.worker.EphemeralMessageCleanupWorker
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EphemeralMessageCleanupWorkerTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val config = Configuration.Builder()
            .setMinimumLoggingLevel(Log.DEBUG)
            .setExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, config)
        db = AppDatabase.getDatabase(context)
        runBlocking {
            db.messageDao().clearAllMessages()
        }
    }

    @After
    fun tearDown() {
        runBlocking {
            db.messageDao().clearAllMessages()
        }
    }

    @Test
    fun workerDeletesMessagesOlderThan24HoursAndPreservesFreshMessages() = runBlocking {
        val now = System.currentTimeMillis()
        val twentyFiveHoursAgo = now - (25L * 3600L * 1000L)
        val twoHoursAgo = now - (2L * 3600L * 1000L)

        // Old message created 25 hours ago (even with future expiresAt) must be deleted after 24h
        val oldMessage = EphemeralMessageEntity(
            id = "msg_old_25h",
            senderId = "user_a",
            senderName = "User A",
            receiverId = "user_b",
            content = "Expired 25h message",
            mediaType = "TEXT",
            createdAt = twentyFiveHoursAgo,
            expiresAt = now + (24L * 3600L * 1000L)
        )

        // Fresh message created 2 hours ago must be preserved
        val freshMessage = EphemeralMessageEntity(
            id = "msg_fresh_2h",
            senderId = "user_a",
            senderName = "User A",
            receiverId = "user_b",
            content = "Active 2h message",
            mediaType = "TEXT",
            createdAt = twoHoursAgo,
            expiresAt = twoHoursAgo + (24L * 3600L * 1000L)
        )

        db.messageDao().insertMessages(listOf(oldMessage, freshMessage))

        val worker = TestListenableWorkerBuilder<EphemeralMessageCleanupWorker>(context).build()
        val result = worker.doWork()

        assertTrue(result is ListenableWorker.Result.Success)
        val outputData = (result as ListenableWorker.Result.Success).outputData
        assertEquals(1, outputData.getInt(EphemeralMessageCleanupWorker.KEY_DELETED_MESSAGES_COUNT, 0))

        val remaining = db.messageDao().getAllActiveMessages().first()
        assertEquals(1, remaining.size)
        assertEquals("msg_fresh_2h", remaining.first().id)
    }

    @Test
    fun schedulerEnqueuesUniquePeriodic24hCleanupWork() {
        EphemeralCleanupScheduler.schedulePeriodicCleanup(context)

        val workInfos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(EphemeralMessageCleanupWorker.WORK_NAME_PERIODIC)
            .get()

        assertEquals(1, workInfos.size)
        val info = workInfos.first()
        assertNotNull(info)
        assertTrue(info.tags.contains(EphemeralMessageCleanupWorker.TAG))
        assertTrue(
            info.state == WorkInfo.State.ENQUEUED || info.state == WorkInfo.State.RUNNING
        )
    }
}
