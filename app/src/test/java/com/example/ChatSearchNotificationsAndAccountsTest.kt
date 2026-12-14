package com.example

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.util.Log
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.data.local.AppDatabase
import com.example.data.local.entities.EphemeralMessageEntity
import com.example.data.local.entities.UserProfileEntity
import com.example.data.model.FriendRequestItem
import com.example.data.repository.AuthRepository
import com.example.service.CallNotificationHelper
import com.example.ui.components.EphemeralChatView
import com.example.ui.screens.MessagesScreen
import com.example.util.CryptoEncryptionManager
import com.example.worker.BackgroundNotificationWorker
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class ChatSearchNotificationsAndAccountsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val config = Configuration.Builder()
            .setMinimumLoggingLevel(Log.DEBUG)
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, config)
        CallNotificationHelper.clearNotifiedHistoryForTests(context)
        context.getSharedPreferences("auth_session_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @After
    fun tearDown() {
        CallNotificationHelper.clearNotifiedHistoryForTests(context)
        context.getSharedPreferences("auth_session_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun authRepositoryDeviceAccountsIsolateNonDeviceUsers() = runBlocking {
        val db = AppDatabase.getDatabase(context)
        db.userDao().insertUser(
            UserProfileEntity(
                id = "u_directory_stranger",
                name = "مستخدم غريب",
                handle = "@stranger",
                email = "stranger@example.com"
            )
        )

        val repo1 = AuthRepository(context)
        try {
            assertTrue(repo1.deviceSavedAccounts.value.isEmpty())

            val accountA = UserProfileEntity(
                id = "u_dev_1",
                name = "سفيان",
                handle = "@sofiane",
                email = "sofiane@litpro.dz",
                isProfileCompleted = true
            )
            val accountB = UserProfileEntity(
                id = "u_dev_2",
                name = "مراد",
                handle = "@mourad",
                email = "mourad@litpro.dz",
                isProfileCompleted = true
            )

            repo1.recordDeviceSignedInAccount(accountA, "PASSWORD")
            repo1.recordDeviceSignedInAccount(accountB, "GOOGLE")
        } finally {
            repo1.cleanup()
        }

        // Re-create AuthRepository to verify SharedPreferences persistence + strict isolation
        val repo2 = AuthRepository(context)
        try {
            val savedIds = repo2.deviceSavedAccounts.value.map { it.id }
            assertEquals(listOf("u_dev_2", "u_dev_1"), savedIds)
            assertFalse(savedIds.contains("u_directory_stranger"))
            assertEquals("PASSWORD", repo2.deviceAccountProviders.value["u_dev_1"])
            assertEquals("GOOGLE", repo2.deviceAccountProviders.value["u_dev_2"])

            repo2.removeSavedDeviceAccount("u_dev_1")
            assertEquals(listOf("u_dev_2"), repo2.deviceSavedAccounts.value.map { it.id })
        } finally {
            repo2.cleanup()
        }
    }

    @Test
    fun callNotificationHelperDecryptsE2ee2MessageAndWorkerPostsPlaintext() = runBlocking {
        val senderId = "sender_e2ee_1"
        val receiverId = "me_e2ee_2"
        val plainText = "السلام عليكم يا صديقي"
        val encrypted = CryptoEncryptionManager.encryptForConversation(
            plainText = plainText,
            senderId = senderId,
            receiverId = receiverId
        )

        val db = AppDatabase.getDatabase(context)
        db.userDao().insertUser(
            UserProfileEntity(
                id = senderId,
                name = "رشيد",
                handle = "@rachid"
            )
        )
        db.messageDao().insertMessage(
            EphemeralMessageEntity(
                id = "msg_e2ee_bg_99",
                senderId = senderId,
                senderName = "رشيد",
                receiverId = receiverId,
                content = encrypted,
                mediaType = "TEXT",
                isEncrypted = true,
                isRead = false,
                createdAt = System.currentTimeMillis(),
                expiresAt = System.currentTimeMillis() + 86_400_000L
            )
        )

        val input = Data.Builder()
            .putString(BackgroundNotificationWorker.KEY_MODE, BackgroundNotificationWorker.MODE_FCM_PUSH)
            .putString(BackgroundNotificationWorker.KEY_TYPE, "MESSAGE")
            .putString(BackgroundNotificationWorker.KEY_MESSAGE_ID, "msg_e2ee_bg_99")
            .putString(BackgroundNotificationWorker.KEY_SENDER_ID, senderId)
            .putString(BackgroundNotificationWorker.KEY_SENDER_NAME, "رشيد")
            .putString(BackgroundNotificationWorker.KEY_PREVIEW, "لديك رسالة جديدة مشفرة")
            .build()

        val worker = TestListenableWorkerBuilder<BackgroundNotificationWorker>(context)
            .setInputData(input)
            .build()
        val result = worker.doWork()
        assertTrue(result is ListenableWorker.Result.Success)

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val posted = Shadows.shadowOf(nm).allNotifications
        assertTrue(posted.isNotEmpty())
        val latest = posted.last()
        val title = latest.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val body = latest.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        assertEquals("رشيد", title)
        assertTrue(body.contains(plainText))
        assertFalse(body.contains("مشفرة"))
    }

    @Test
    fun ephemeralChatViewKeywordSearchFiltersAndCyclesMatches() {
        val peer = UserProfileEntity(id = "peer_s1", name = "عمر", handle = "@omar")
        val now = System.currentTimeMillis()
        val msgs = listOf(
            EphemeralMessageEntity(
                id = "m_s1",
                senderId = "peer_s1",
                senderName = "عمر",
                receiverId = "me_1",
                content = "موعد التسليم غداً",
                mediaType = "TEXT",
                createdAt = now - 30_000L,
                expiresAt = now + 86_400_000L
            ),
            EphemeralMessageEntity(
                id = "m_s2",
                senderId = "me_1",
                senderName = "أنا",
                receiverId = "peer_s1",
                content = "مرحباً كيف حالك",
                mediaType = "TEXT",
                createdAt = now - 20_000L,
                expiresAt = now + 86_400_000L
            ),
            EphemeralMessageEntity(
                id = "m_s3",
                senderId = "peer_s1",
                senderName = "عمر",
                receiverId = "me_1",
                content = "تأكيد التسليم النهائي",
                mediaType = "TEXT",
                createdAt = now - 10_000L,
                expiresAt = now + 86_400_000L
            )
        )

        composeTestRule.setContent {
            MaterialTheme {
                EphemeralChatView(
                    peer = peer,
                    messages = msgs,
                    onSendMessage = { _, _, _, _, _ -> },
                    onBack = {},
                    onSelfDestruct = {},
                    onReadAndBurn = { _, _ -> },
                    currentUserId = "me_1"
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_search_toggle_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_search_bar").assertIsDisplayed()

        composeTestRule.onNodeWithTag("chat_search_input").performTextInput("التسليم")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_search_count").assertIsDisplayed()
        composeTestRule.onNodeWithText("1/2").assertIsDisplayed()

        composeTestRule.onNodeWithTag("chat_search_next_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("2/2").assertIsDisplayed()

        composeTestRule.onNodeWithTag("chat_search_prev_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("1/2").assertIsDisplayed()

        composeTestRule.onNodeWithTag("chat_search_close_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_search_bar").assertDoesNotExist()
    }

    @Test
    fun messagesScreenInstagramInboxHeaderFilterPillsAndTabsWork() {
        var accountSwitcherOpened = false
        val peer = UserProfileEntity(id = "peer_inbox_1", name = "ياسين", handle = "@yacine")
        val now = System.currentTimeMillis()
        val msg = EphemeralMessageEntity(
            id = "msg_inbox_1",
            senderId = "peer_inbox_1",
            senderName = "ياسين",
            receiverId = "me_inbox",
            content = "نلتقي عند الساعة الثالثة",
            mediaType = "TEXT",
            isRead = false,
            createdAt = now - 5_000L,
            expiresAt = now + 86_400_000L
        )
        val req = FriendRequestItem(
            id = "req_1",
            senderId = "u_req_1",
            senderName = "بلال",
            senderHandle = "@bilal"
        )

        composeTestRule.setContent {
            MaterialTheme {
                MessagesScreen(
                    peers = listOf(peer),
                    onSelectPeer = {},
                    allMessages = listOf(msg),
                    currentUserId = "me_inbox",
                    currentUserHandle = "@izem.us",
                    incomingFriendRequests = listOf(req),
                    onOpenAccountSwitcher = { accountSwitcherOpened = true },
                    onCleanExpiredNow = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("izem.us").assertIsDisplayed()
        composeTestRule.onNodeWithTag("conversation_card_peer_inbox_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("unread_dot_peer_inbox_1", useUnmergedTree = true).assertIsDisplayed()

        composeTestRule.onNodeWithTag("messages_account_switcher_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(accountSwitcherOpened)

        composeTestRule.onNodeWithTag("messages_filter_row")
            .performScrollToNode(hasTestTag("messages_requests_tab"))
        composeTestRule.onNodeWithTag("messages_requests_tab").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("بلال").assertIsDisplayed()

        composeTestRule.onNodeWithTag("messages_filter_row")
            .performScrollToNode(hasTestTag("messages_groups_tab"))
        composeTestRule.onNodeWithTag("messages_groups_tab").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("create_group_button").assertIsDisplayed()

        composeTestRule.onNodeWithTag("messages_filter_row")
            .performScrollToNode(hasTestTag("messages_voice_rooms_tab"))
        composeTestRule.onNodeWithTag("messages_voice_rooms_tab").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("voice_rooms_tab_content").assertIsDisplayed()

        composeTestRule.onNodeWithTag("messages_filter_row")
            .performScrollToNode(hasTestTag("messages_direct_tab"))
        composeTestRule.onNodeWithTag("messages_direct_tab").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("conversation_card_peer_inbox_1").assertIsDisplayed()
    }
}
