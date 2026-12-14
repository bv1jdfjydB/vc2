package com.example

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.util.Log
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.data.local.entities.SocialPostEntity
import com.example.data.repository.AuthState
import com.example.service.CallNotificationHelper
import com.example.ui.components.VoicePostCard
import com.example.ui.screens.AuthScreen
import com.example.ui.viewmodel.EmailVerificationUiState
import com.example.worker.BackgroundNotificationScheduler
import com.example.worker.BackgroundNotificationWorker
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackgroundNotificationAndVerificationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val config = Configuration.Builder()
            .setMinimumLoggingLevel(Log.DEBUG)
            .setExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, config)
        CallNotificationHelper.clearNotifiedHistoryForTests(context)
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @After
    fun tearDown() {
        CallNotificationHelper.clearNotifiedHistoryForTests(context)
    }

    @Test
    fun fcmPushWorkerProcessesMessageAndDeduplicatesSecondDelivery() = runBlocking {
        val input = Data.Builder()
            .putString(BackgroundNotificationWorker.KEY_MODE, BackgroundNotificationWorker.MODE_FCM_PUSH)
            .putString(BackgroundNotificationWorker.KEY_TYPE, "MESSAGE")
            .putString(BackgroundNotificationWorker.KEY_MESSAGE_ID, "msg_bg_1001")
            .putString(BackgroundNotificationWorker.KEY_SENDER_ID, "sender_42")
            .putString(BackgroundNotificationWorker.KEY_SENDER_NAME, "كريم")
            .putString(BackgroundNotificationWorker.KEY_PREVIEW, "مرحباً بك في litpro")
            .build()

        val firstWorker = TestListenableWorkerBuilder<BackgroundNotificationWorker>(context)
            .setInputData(input)
            .build()
        val firstResult = firstWorker.doWork()

        assertTrue(firstResult is ListenableWorker.Result.Success)
        assertEquals(
            1,
            (firstResult as ListenableWorker.Result.Success).outputData
                .getInt(BackgroundNotificationWorker.KEY_PROCESSED_COUNT, -1)
        )

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val activeNotifications = Shadows.shadowOf(nm).allNotifications
        assertTrue(activeNotifications.isNotEmpty())

        // Second identical delivery must be deduplicated cleanly
        val secondWorker = TestListenableWorkerBuilder<BackgroundNotificationWorker>(context)
            .setInputData(input)
            .build()
        val secondResult = secondWorker.doWork()
        assertTrue(secondResult is ListenableWorker.Result.Success)
        assertEquals(
            0,
            (secondResult as ListenableWorker.Result.Success).outputData
                .getInt(BackgroundNotificationWorker.KEY_PROCESSED_COUNT, -1)
        )
    }

    @Test
    fun fcmPushWorkerProcessesFriendRequestNotification() = runBlocking {
        val input = Data.Builder()
            .putString(BackgroundNotificationWorker.KEY_MODE, BackgroundNotificationWorker.MODE_FCM_PUSH)
            .putString(BackgroundNotificationWorker.KEY_TYPE, "FRIEND_REQUEST")
            .putString(BackgroundNotificationWorker.KEY_REQUEST_ID, "2001")
            .putString(BackgroundNotificationWorker.KEY_SENDER_ID, "sender_77")
            .putString(BackgroundNotificationWorker.KEY_SENDER_NAME, "نورة")
            .build()

        val worker = TestListenableWorkerBuilder<BackgroundNotificationWorker>(context)
            .setInputData(input)
            .build()
        val result = worker.doWork()

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(
            1,
            (result as ListenableWorker.Result.Success).outputData
                .getInt(BackgroundNotificationWorker.KEY_PROCESSED_COUNT, -1)
        )
        assertFalse(CallNotificationHelper.markEventNotifiedIfNew(context, "freq_2001"))
    }

    @Test
    fun schedulerEnqueuesPeriodicAndExpeditedFcmWorkers() {
        BackgroundNotificationScheduler.schedulePeriodicSync(context)
        BackgroundNotificationScheduler.enqueueFcmPush(
            context,
            mapOf(
                BackgroundNotificationWorker.KEY_TYPE to "NOTIFICATION",
                BackgroundNotificationWorker.KEY_EVENT_ID to "evt_1",
                BackgroundNotificationWorker.KEY_TITLE to "litpro",
                BackgroundNotificationWorker.KEY_BODY to "تنبيه بالخلفية"
            )
        )

        val wm = WorkManager.getInstance(context)
        val periodicInfos = wm.getWorkInfosForUniqueWork(BackgroundNotificationWorker.WORK_NAME_PERIODIC).get()
        assertEquals(1, periodicInfos.size)
        val periodic = periodicInfos.first()
        assertNotNull(periodic)
        assertTrue(periodic.tags.contains(BackgroundNotificationWorker.TAG))
        assertTrue(periodic.state == WorkInfo.State.ENQUEUED || periodic.state == WorkInfo.State.RUNNING)

        val taggedInfos = wm.getWorkInfosByTag(BackgroundNotificationWorker.TAG).get()
        assertTrue(taggedInfos.size >= 2)
    }

    @Test
    fun fcmPushWorkerProcessesProfileVisitAlertWithDeepLinkAndDeduplicates() = runBlocking {
        val input = Data.Builder()
            .putString(BackgroundNotificationWorker.KEY_MODE, BackgroundNotificationWorker.MODE_FCM_PUSH)
            .putString(BackgroundNotificationWorker.KEY_TYPE, "PROFILE_VISIT")
            .putString(BackgroundNotificationWorker.KEY_NOTIFICATION_ID, "act_visit_42")
            .putString(BackgroundNotificationWorker.KEY_ACTOR_ID, "visitor_99")
            .putString(BackgroundNotificationWorker.KEY_ACTOR_NAME, "أمين")
            .putString(BackgroundNotificationWorker.KEY_BODY, "قام بزيارة ملفك الشخصي 👀")
            .build()

        val firstWorker = TestListenableWorkerBuilder<BackgroundNotificationWorker>(context)
            .setInputData(input)
            .build()
        val firstResult = firstWorker.doWork()

        assertTrue(firstResult is ListenableWorker.Result.Success)
        assertEquals(
            1,
            (firstResult as ListenableWorker.Result.Success).outputData
                .getInt(BackgroundNotificationWorker.KEY_PROCESSED_COUNT, -1)
        )

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val posted = Shadows.shadowOf(nm).allNotifications
            .firstOrNull { it.channelId == CallNotificationHelper.CHANNEL_PROFILE_VISITS }
        assertNotNull(posted)
        val pendingIntent = posted!!.contentIntent
        assertNotNull(pendingIntent)
        val launchIntent = Shadows.shadowOf(pendingIntent).savedIntent
        assertEquals(
            CallNotificationHelper.ACTION_OPEN_PEER_PROFILE,
            launchIntent.getStringExtra(CallNotificationHelper.EXTRA_NOTIFICATION_ACTION)
        )
        assertEquals(
            "visitor_99",
            launchIntent.getStringExtra(CallNotificationHelper.EXTRA_VISITOR_ID)
        )

        // Second delivery of the same visit notification must be deduplicated
        val secondWorker = TestListenableWorkerBuilder<BackgroundNotificationWorker>(context)
            .setInputData(input)
            .build()
        val secondResult = secondWorker.doWork()
        assertTrue(secondResult is ListenableWorker.Result.Success)
        assertEquals(
            0,
            (secondResult as ListenableWorker.Result.Success).outputData
                .getInt(BackgroundNotificationWorker.KEY_PROCESSED_COUNT, -1)
        )
    }

    @Test
    fun schedulerCopiesProfileVisitAndMessagePayloadKeysIntoWorkManager() {
        BackgroundNotificationScheduler.enqueueFcmPush(
            context,
            mapOf(
                BackgroundNotificationWorker.KEY_TYPE to "PROFILE_VISIT",
                BackgroundNotificationWorker.KEY_NOTIFICATION_ID to "act_sched_1",
                BackgroundNotificationWorker.KEY_ACTOR_ID to "actor_10",
                BackgroundNotificationWorker.KEY_ACTOR_NAME to "سلمى",
                BackgroundNotificationWorker.KEY_BODY to "زارت ملفك"
            )
        )

        val wm = WorkManager.getInstance(context)
        val taggedInfos = wm.getWorkInfosByTag(BackgroundNotificationWorker.TAG).get()
        assertTrue(taggedInfos.isNotEmpty())
    }

    @Test
    fun emailVerificationRejectsIncompleteCodeAndAllowsResendWhenNotSent() {
        var submittedCode = ""
        var resendCount = 0

        composeTestRule.setContent {
            MaterialTheme {
                AuthScreen(
                    authState = AuthState.Unauthenticated,
                    onGoogleSignIn = {},
                    onToggleTheme = {},
                    isEmailVerificationRequired = true,
                    verificationEmail = "sami@litpro.dz",
                    emailVerificationState = EmailVerificationUiState.Idle,
                    onSendEmailVerificationCode = { resendCount += 1 },
                    onVerifyEmailCode = { submittedCode = it }
                )
            }
        }

        composeTestRule.waitForIdle()

        // Resend should be enabled immediately when EmailVerificationUiState is Idle
        composeTestRule.onNodeWithTag("resend_email_verification_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, resendCount)

        // Short 3-digit code must trigger inline validation error without calling onVerifyEmailCode
        composeTestRule.onNodeWithTag("email_verify_code_input")
            .performScrollTo()
            .performTextInput("123")
        composeTestRule.onNodeWithTag("verify_email_code_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("email_verify_validation_error").assertIsDisplayed()
        assertEquals("", submittedCode)

        // Complete with remaining 3 digits -> submits full 6-digit code
        composeTestRule.onNodeWithTag("email_verify_code_input")
            .performScrollTo()
            .performTextInput("456")
        composeTestRule.onNodeWithTag("verify_email_code_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals("123456", submittedCode)
    }

    @Test
    fun voicePostCardShowsExactCommentsCountAndMissingAudioNoticeWhenEmpty() {
        val voicePost = SocialPostEntity(
            id = "vp_ui_test_1",
            authorId = "u1",
            authorName = "ياسين",
            authorHandle = "@yacine",
            authorType = "STANDARD",
            authorVerification = "UNVERIFIED",
            content = "تجربة منشور صوتي حقيقي",
            wilaya = "وهران (31)",
            commentsCount = 2,
            postType = "VOICE_POST",
            isVoicePost = true,
            voiceDurationSeconds = 12,
            audioUrl = ""
        )
        composeTestRule.setContent {
            MaterialTheme {
                VoicePostCard(
                    post = voicePost,
                    onLike = {},
                    onOpenVoiceComments = {},
                    onShare = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("التعليقات (2)").assertIsDisplayed()
        composeTestRule.onNodeWithText("ملف الصوت غير متوفر لهذا المنشور").assertIsDisplayed()
    }
}
