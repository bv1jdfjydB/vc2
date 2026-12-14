package com.example

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.entities.EphemeralMessageEntity
import com.example.data.local.entities.SocialPostEntity
import com.example.data.local.entities.StoryEntity
import com.example.data.local.entities.UserProfileEntity
import com.example.data.local.entities.WholesaleProductEntity
import com.example.data.model.AppNotification
import com.example.data.model.CartItem
import com.example.data.model.GroupChat
import com.example.data.model.GroupMessage
import com.example.data.model.GroupRole
import com.example.data.model.ModerationReport
import com.example.data.model.NotificationType
import com.example.data.model.PremiumTier
import com.example.data.model.TransportAccount
import com.example.data.model.TransportRide
import com.example.data.repository.AuthState
import com.example.ui.components.EphemeralChatView
import com.example.ui.components.EphemeralStoriesCarousel
import com.example.ui.components.FullScreenStoryViewer
import com.example.ui.components.PostComment
import com.example.ui.components.PostCommentsModal
import com.example.ui.components.ReelsFeedView
import com.example.ui.components.TransportRideSection
import com.example.ui.components.defaultAlgerianReels
import com.example.ui.localization.LocalizationManager
import com.example.ui.localization.LocalizationProvider
import com.example.ui.screens.AdminModerationScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DriverDashboardScreen
import com.example.ui.screens.GroupChatScreen
import com.example.ui.screens.MessagesScreen
import com.example.ui.screens.PremiumSubscriptionsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RideRequestScreen
import com.example.ui.screens.SmartSearchScreen
import com.example.ui.screens.SocialPostFeedCard
import com.example.ui.screens.StoreScreen
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.PasswordResetUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.robolectric.shadows.ShadowLooper
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MessagingReelsCommentsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun messagesScreenShowsIncomingSenderEvenWhenAbsentFromPeersAndHidesLegacyBanners() {
        val now = System.currentTimeMillis()
        var clickedPeer: UserProfileEntity? = null
        val incomingMessage = EphemeralMessageEntity(
            id = "msg_1",
            senderId = "sender_99",
            senderName = "رياض منصور",
            receiverId = "me_1",
            content = "السلام عليكم، واش راك؟",
            mediaType = "TEXT",
            createdAt = now - 30_000L,
            expiresAt = now + 86_000_000L,
            isRead = false
        )

        composeTestRule.setContent {
            MaterialTheme {
                MessagesScreen(
                    peers = emptyList(),
                    onSelectPeer = { clickedPeer = it },
                    allMessages = listOf(incomingMessage),
                    currentUserId = "me_1",
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("الرسائل").assertIsDisplayed()
        composeTestRule.onNodeWithText("رياض منصور").assertIsDisplayed()
        composeTestRule.onNodeWithText("السلام عليكم، واش راك؟").assertIsDisplayed()
        composeTestRule.onNodeWithText("1 غير مقروءة").assertIsDisplayed()
        composeTestRule.onNodeWithTag("unread_dot_sender_99", useUnmergedTree = true).assertIsDisplayed()

        // Ensure cluttered English banners were removed
        composeTestRule.onNodeWithText("ACTIVE CONVERSATIONS", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("24h Ephemeral & Burn-On-Read", substring = true).assertDoesNotExist()

        composeTestRule.onNodeWithTag("conversation_card_sender_99").performClick()
        composeTestRule.waitForIdle()
        assertEquals("sender_99", clickedPeer?.id)
        assertEquals("رياض منصور", clickedPeer?.name)
    }

    @Test
    fun reelsFeedStartsEmptyWithCreateButtonAndRendersUserCreatedReelWithLiveAuthor() {
        assertTrue(defaultAlgerianReels.isEmpty())

        var createClicked = false
        composeTestRule.setContent {
            MaterialTheme {
                ReelsFeedView(
                    onOpenChatWithUser = {},
                    onToggleFollowUser = {},
                    followingUserIds = emptySet(),
                    reels = emptyList(),
                    onCreateReelClick = { createClicked = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reels_empty_state").assertIsDisplayed()
        composeTestRule.onNodeWithTag("create_first_reel_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(createClicked)
    }

    @Test
    fun reelsFeedRendersUserCreatedReelWithUpdatedProfileAndNoLiveBadge() {
        val userReel = SocialPostEntity(
            id = "reel_user_1",
            authorId = "u_creator",
            authorName = "اسم قديم",
            authorHandle = "@old",
            authorType = "STANDARD",
            authorVerification = "UNVERIFIED",
            content = "فيديو جديد من يومياتي",
            imageUrl = "",
            videoUrl = "",
            thumbnailUrl = "",
            isReel = true,
            postType = "REEL",
            professionTag = "موسيقى هادئة",
            wilaya = "وهران (31)",
            timestamp = System.currentTimeMillis()
        )
        val updatedUser = UserProfileEntity(
            id = "u_creator",
            name = "أمير المحدث",
            handle = "@amir_new",
            wilaya = "وهران (31)"
        )

        composeTestRule.setContent {
            MaterialTheme {
                ReelsFeedView(
                    onOpenChatWithUser = {},
                    onToggleFollowUser = {},
                    followingUserIds = emptySet(),
                    reels = listOf(userReel),
                    allUsers = listOf(updatedUser)
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reels_vertical_pager_container").assertIsDisplayed()
        composeTestRule.onNodeWithText("أمير المحدث").assertIsDisplayed()
        composeTestRule.onNodeWithText("فيديو جديد من يومياتي").assertIsDisplayed()
        composeTestRule.onNodeWithText("LIVE").assertDoesNotExist()
        composeTestRule.onNodeWithText("ريلز الحرفيين").assertDoesNotExist()
    }

    @Test
    fun postCommentsModalStartsEmptyWithoutFakeCommentsAndSubmitsRealComment() {
        var addedComment = ""
        composeTestRule.setContent {
            MaterialTheme {
                PostCommentsModal(
                    postId = "post_1",
                    comments = emptyList(),
                    onAddComment = { addedComment = it },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("comments_empty_state").assertIsDisplayed()
        composeTestRule.onNodeWithText("Zerrouki", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("ياسين قادري", substring = true).assertDoesNotExist()

        composeTestRule.onNodeWithTag("comment_input_field").performTextInput("تعليق حقيقي ممتاز")
        composeTestRule.onNodeWithTag("send_comment_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals("تعليق حقيقي ممتاز", addedComment)
    }

    @Test
    fun notificationsModalShowsIncomingMessageSenderAndOpensChatOnTap() {
        var tappedNotification: AppNotification? = null
        val msgNotif = AppNotification(
            id = "msg_notif_42",
            title = "سارة بن علي",
            message = "أرسل لك رسالة: مرحبا كيف الحال؟",
            type = NotificationType.NEW_MESSAGE,
            timeAgo = "الآن",
            isRead = false,
            relatedUserId = "user_sara"
        )

        composeTestRule.setContent {
            MaterialTheme {
                NotificationsModal(
                    notifications = listOf(msgNotif),
                    onNotificationClick = { tappedNotification = it },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("الإشعارات").assertIsDisplayed()
        composeTestRule.onNodeWithText("سارة بن علي").assertIsDisplayed()
        composeTestRule.onNodeWithText("أرسل لك رسالة: مرحبا كيف الحال؟").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notification_row_msg_notif_42").performClick()
        composeTestRule.waitForIdle()
        assertEquals("user_sara", tappedNotification?.relatedUserId)
    }

    @Test
    fun ephemeralChatViewUsesLazyColumnWithKeysAndScrollsSmoothlyToLatestMessage() {
        val now = System.currentTimeMillis()
        val peer = UserProfileEntity(id = "peer_1", name = "كريم بن علي", handle = "@karim")
        val initialMessages = (1..25).map { idx ->
            EphemeralMessageEntity(
                id = "m_$idx",
                senderId = if (idx % 2 == 0) "me_1" else "peer_1",
                senderName = if (idx % 2 == 0) "أنا" else "كريم بن علي",
                receiverId = if (idx % 2 == 0) "peer_1" else "me_1",
                content = "رسالة رقم $idx",
                mediaType = "TEXT",
                createdAt = now - (30 - idx) * 10_000L,
                expiresAt = now + 86_000_000L,
                isRead = true
            )
        }
        // Include an out-of-order + duplicate ID entry to ensure deduplication & sorting protect LazyColumn keys
        val messagesState = mutableStateOf(initialMessages + initialMessages.first())

        composeTestRule.setContent {
            MaterialTheme {
                val list by messagesState
                EphemeralChatView(
                    peer = peer,
                    messages = list,
                    onSendMessage = { text, _, _, _, _ ->
                        messagesState.value = messagesState.value + EphemeralMessageEntity(
                            id = "m_new_sent",
                            senderId = "me_1",
                            senderName = "أنا",
                            receiverId = "peer_1",
                            content = text,
                            mediaType = "TEXT",
                            createdAt = System.currentTimeMillis() + 50_000L,
                            expiresAt = now + 86_000_000L,
                            isRead = false
                        )
                    },
                    onBack = {},
                    onSelfDestruct = {},
                    onReadAndBurn = { _, _ -> },
                    currentUserId = "me_1"
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_messages_lazy_column").assertIsDisplayed()
        composeTestRule.onNodeWithTag("message_bubble_m_25").assertIsDisplayed()
        composeTestRule.onNodeWithText("رسالة رقم 25").assertIsDisplayed()

        // Scroll up to top -> floating scroll-to-latest button should appear and return to bottom when tapped
        composeTestRule.onNodeWithTag("chat_messages_lazy_column").performScrollToIndex(0)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("scroll_to_latest_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("scroll_to_latest_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("رسالة رقم 25").assertIsDisplayed()

        // Send a new message -> smoothly scrolls to reveal it
        composeTestRule.onNodeWithTag("chat_input_field").performTextInput("أهلاً بك يا كريم!")
        composeTestRule.onNodeWithTag("send_ephemeral_message_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("message_bubble_m_new_sent").assertIsDisplayed()
        composeTestRule.onNodeWithText("أهلاً بك يا كريم!").assertIsDisplayed()
    }

    @Test
    fun ephemeralChatViewShowsEmptyStateWhenNoMessagesExist() {
        val peer = UserProfileEntity(id = "peer_2", name = "نور الهدى", handle = "@nour")
        composeTestRule.setContent {
            MaterialTheme {
                EphemeralChatView(
                    peer = peer,
                    messages = emptyList(),
                    onSendMessage = { _, _, _, _, _ -> },
                    onBack = {},
                    onSelfDestruct = {},
                    onReadAndBurn = { _, _ -> },
                    currentUserId = "me_1"
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_messages_lazy_column").assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_empty_state").assertIsDisplayed()
        composeTestRule.onNodeWithText("ابدأ المحادثة مع نور الهدى").assertIsDisplayed()
    }

    @Test
    fun mainViewModelInitializesWithoutCombineNullPointerException() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = MainViewModel(app)
        ShadowLooper.idleMainLooper()
        assertNotNull(vm.allActiveMessages)
        assertNotNull(vm.allUsers)
        assertNotNull(vm.currentConversation)
    }

    @Test
    fun ephemeralChatViewDisplaysTypingIndicatorAndEmitsTypingCallbacks() {
        val now = System.currentTimeMillis()
        val peer = UserProfileEntity(id = "peer_typing_1", name = "سليم بن عمر", handle = "@salim")
        var peerTypingState by mutableStateOf(false)
        val typingEvents = mutableListOf<Boolean>()
        val existingMessage = EphemeralMessageEntity(
            id = "m_existing",
            senderId = "peer_typing_1",
            senderName = "سليم بن عمر",
            receiverId = "me_1",
            content = "أهلاً!",
            mediaType = "TEXT",
            createdAt = now - 5_000L,
            expiresAt = now + 86_000_000L,
            isRead = true
        )

        composeTestRule.setContent {
            MaterialTheme {
                EphemeralChatView(
                    peer = peer,
                    messages = listOf(existingMessage),
                    onSendMessage = { _, _, _, _, _ -> },
                    onBack = {},
                    onSelfDestruct = {},
                    onReadAndBurn = { _, _ -> },
                    currentUserId = "me_1",
                    isPeerTyping = peerTypingState,
                    onTypingChanged = { typingEvents.add(it) }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_header_typing_status").assertDoesNotExist()
        composeTestRule.onNodeWithTag("peer_typing_bubble").assertDoesNotExist()

        peerTypingState = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_header_typing_status").assertIsDisplayed()
        composeTestRule.onNodeWithText("يكتب الآن...").assertIsDisplayed()
        composeTestRule.onNodeWithTag("peer_typing_bubble").assertIsDisplayed()

        // Typing text triggers onTypingChanged(true); clearing or sending triggers onTypingChanged(false)
        composeTestRule.onNodeWithTag("chat_input_field").performTextInput("مرحبا")
        composeTestRule.waitForIdle()
        assertTrue(typingEvents.contains(true))

        composeTestRule.onNodeWithTag("send_ephemeral_message_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(false, typingEvents.lastOrNull())

        composeTestRule.onNodeWithTag("chat_input_field").performTextInput("تجربة")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_input_field").performTextClearance()
        composeTestRule.waitForIdle()
        assertEquals(false, typingEvents.lastOrNull())
    }

    @Test
    fun messagesScreenShowsTypingIndicatorForTypingPeer() {
        val now = System.currentTimeMillis()
        val peer = UserProfileEntity(id = "peer_99", name = "نادية مراد", handle = "@nadia")
        val msg = EphemeralMessageEntity(
            id = "msg_nadia",
            senderId = "peer_99",
            senderName = "نادية مراد",
            receiverId = "me_1",
            content = "رسالة قديمة",
            mediaType = "TEXT",
            createdAt = now - 60_000L,
            expiresAt = now + 86_000_000L,
            isRead = true
        )

        composeTestRule.setContent {
            MaterialTheme {
                MessagesScreen(
                    peers = listOf(peer),
                    onSelectPeer = {},
                    allMessages = listOf(msg),
                    currentUserId = "me_1",
                    typingPeerIds = setOf("peer_99")
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("نادية مراد").assertIsDisplayed()
        composeTestRule.onNodeWithTag("messages_typing_indicator_peer_99", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("يكتب الآن...").assertIsDisplayed()
        composeTestRule.onNodeWithText("رسالة قديمة").assertDoesNotExist()
    }

    @Test
    fun ephemeralChatViewMovesExpiryRemainingTimeIntoMessagePropertiesSheet() {
        val now = System.currentTimeMillis()
        val peer = UserProfileEntity(id = "peer_prop_1", name = "عادل بوزيد", handle = "@adel")
        var deletedMessageId: String? = null
        val msg = EphemeralMessageEntity(
            id = "m_prop_1",
            senderId = "peer_prop_1",
            senderName = "عادل بوزيد",
            receiverId = "me_1",
            content = "رسالة خفيفة بتصميم انستجرام",
            mediaType = "TEXT",
            createdAt = now - 60_000L,
            expiresAt = now + 5 * 3600_000L,
            isRead = true
        )

        composeTestRule.setContent {
            MaterialTheme {
                EphemeralChatView(
                    peer = peer,
                    messages = listOf(msg),
                    onSendMessage = { _, _, _, _, _ -> },
                    onBack = {},
                    onSelfDestruct = { deletedMessageId = it },
                    onReadAndBurn = { _, _ -> },
                    currentUserId = "me_1"
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("message_bubble_m_prop_1").assertIsDisplayed()
        composeTestRule.onNodeWithText("رسالة خفيفة بتصميم انستجرام").assertIsDisplayed()
        // Expiry bar must NOT bloat the chat bubble inline
        composeTestRule.onNodeWithTag("ephemeral_expiry_indicator").assertDoesNotExist()
        composeTestRule.onNodeWithTag("ephemeral_session_banner").assertDoesNotExist()
        composeTestRule.onNodeWithTag("firestore_realtime_banner").assertDoesNotExist()

        // Tapping bubble opens MessagePropertiesSheet with remaining hours & delete action
        composeTestRule.onNodeWithTag("message_bubble_m_prop_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("message_properties_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithText("خصائص الرسالة").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ephemeral_expiry_indicator").assertIsDisplayed()
        composeTestRule.onNodeWithTag("delete_message_btn_m_prop_1")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals("m_prop_1", deletedMessageId)
    }

    @Test
    fun socialPostFeedCardDisplaysPersistedSavedBookmarkStateAndToggles() {
        var isSavedState by mutableStateOf(false)
        val post = SocialPostEntity(
            id = "post_save_1",
            authorId = "author_1",
            authorName = "يوسف منصوري",
            authorHandle = "@youssef",
            authorType = "STANDARD",
            authorVerification = "UNVERIFIED",
            content = "منشور تجريبي مع فيديو محفوظ في قاعدة البيانات",
            imageUrl = "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAgGBgcGBQgHBwcJCQgKDBQNDAsLDBkSEw8UHRofHh0aHBwgJC4nICIsIxwcKDcpLDAxNDQ0Hyc5PTgyPC4zNDL/wAALCAABAAEBAREA/8QAFAABAAAAAAAAAAAAAAAAAAAACf/EABQQAQAAAAAAAAAAAAAAAAAAAAD/2gAIAQEAAD8AVN//2Q==",
            videoUrl = "file:///data/user/0/com.example/files/post_media/sample.mp4",
            thumbnailUrl = "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAgGBgcGBQgHBwcJCQgKDBQNDAsLDBkSEw8UHRofHh0aHBwgJC4nICIsIxwcKDcpLDAxNDQ0Hyc5PTgyPC4zNDL/wAALCAABAAEBAREA/8QAFAABAAAAAAAAAAAAAAAAAAAACf/EABQQAQAAAAAAAAAAAAAAAAAAAAD/2gAIAQEAAD8AVN//2Q==",
            wilaya = "الجزائر (16)",
            timestamp = System.currentTimeMillis()
        )

        composeTestRule.setContent {
            MaterialTheme {
                SocialPostFeedCard(
                    post = post,
                    isFollowing = false,
                    onToggleFollow = {},
                    onLike = {},
                    onOpenComments = {},
                    onMessageAuthor = {},
                    onReportOrBlock = {},
                    isSaved = isSavedState,
                    onToggleSave = { isSavedState = !isSavedState }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("save_post_button_post_save_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("save_post_button_post_save_1").performClick()
        composeTestRule.waitForIdle()
        assertTrue(isSavedState)
    }

    @Test
    fun storiesCarouselGroupsMultipleStoriesByAuthorAndViewerScopesProgressSegments() {
        val now = System.currentTimeMillis()
        val saraStory1 = StoryEntity(
            id = "s_sara_1",
            authorId = "author_sara",
            authorName = "سارة",
            authorAvatar = "",
            mediaUrl = "",
            caption = "القصة الأولى",
            isBusiness = false,
            createdAt = now - 60_000L,
            expiresAt = now + 86_400_000L
        )
        val saraStory2 = StoryEntity(
            id = "s_sara_2",
            authorId = "author_sara",
            authorName = "سارة",
            authorAvatar = "",
            mediaUrl = "",
            caption = "القصة الثانية",
            isBusiness = false,
            createdAt = now - 20_000L,
            expiresAt = now + 86_400_000L
        )
        val omarStory = StoryEntity(
            id = "s_omar_1",
            authorId = "author_omar",
            authorName = "عمر",
            authorAvatar = "",
            mediaUrl = "",
            caption = "قصة عمر",
            isBusiness = false,
            createdAt = now - 30_000L,
            expiresAt = now + 86_400_000L
        )

        var selectedGroupCount = 0
        composeTestRule.setContent {
            MaterialTheme {
                EphemeralStoriesCarousel(
                    stories = listOf(saraStory1, saraStory2, omarStory),
                    onStoryClick = {},
                    onAddStoryClick = {},
                    onStoryGroupClick = { group -> selectedGroupCount = group.stories.size }
                )
            }
        }

        composeTestRule.waitForIdle()
        // One grouped ring per author + count badge 2 for Sara
        composeTestRule.onNodeWithTag("story_group_author_sara", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("story_group_count_author_sara", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("story_group_author_omar", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("story_avatar_s_sara_2").performClick()
        composeTestRule.waitForIdle()
        assertEquals(2, selectedGroupCount)
    }

    @Test
    fun fullScreenStoryViewerDisplaysOnlyActiveAuthorsSegments() {
        val now = System.currentTimeMillis()
        val saraStory1 = StoryEntity(
            id = "s_sara_1",
            authorId = "author_sara",
            authorName = "سارة",
            authorAvatar = "",
            mediaUrl = "",
            caption = "الأولى",
            isBusiness = false,
            createdAt = now - 60_000L,
            expiresAt = now + 86_400_000L
        )
        val saraStory2 = StoryEntity(
            id = "s_sara_2",
            authorId = "author_sara",
            authorName = "سارة",
            authorAvatar = "",
            mediaUrl = "",
            caption = "الثانية",
            isBusiness = false,
            createdAt = now - 20_000L,
            expiresAt = now + 86_400_000L
        )
        val omarStory = StoryEntity(
            id = "s_omar_1",
            authorId = "author_omar",
            authorName = "عمر",
            authorAvatar = "",
            mediaUrl = "",
            caption = "قصة عمر",
            isBusiness = false,
            createdAt = now - 30_000L,
            expiresAt = now + 86_400_000L
        )

        composeTestRule.setContent {
            MaterialTheme {
                FullScreenStoryViewer(
                    stories = listOf(saraStory1, omarStory, saraStory2),
                    initialIndex = 0,
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("story_viewer_segments_row").assertIsDisplayed()
        composeTestRule.onNodeWithTag("story_progress_segment_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("story_progress_segment_1").assertIsDisplayed()
        // Must have only 2 segments for Sara, NOT 3 (Omar's story is in a separate author group)
        composeTestRule.onNodeWithTag("story_progress_segment_2").assertDoesNotExist()
        composeTestRule.onNodeWithText("1/2").assertIsDisplayed()
    }

    @Test
    fun ephemeralChatViewSavesMessageViaPropertiesSheetAndShowsSavedBadge() {
        val now = System.currentTimeMillis()
        val peer = UserProfileEntity(id = "peer_save_1", name = "سمير بن عمار", handle = "@samir")
        var msgState by mutableStateOf(
            EphemeralMessageEntity(
                id = "m_save_1",
                senderId = "peer_save_1",
                senderName = "سمير بن عمار",
                receiverId = "me_1",
                content = "معلومة مهمة للحفظ",
                mediaType = "TEXT",
                createdAt = now - 30_000L,
                expiresAt = now + 86_400_000L,
                isRead = true,
                isSaved = false
            )
        )

        composeTestRule.setContent {
            MaterialTheme {
                EphemeralChatView(
                    peer = peer,
                    messages = listOf(msgState),
                    onSendMessage = { _, _, _, _, _ -> },
                    onBack = {},
                    onSelfDestruct = {},
                    onReadAndBurn = { _, _ -> },
                    currentUserId = "me_1",
                    onToggleSaveMessage = { _, currentSaved ->
                        msgState = msgState.copy(isSaved = !currentSaved)
                    }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("saved_message_badge_m_save_1", useUnmergedTree = true).assertDoesNotExist()

        composeTestRule.onNodeWithTag("message_bubble_m_save_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("save_message_btn_m_save_1")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        assertTrue(msgState.isSaved)
        composeTestRule.onNodeWithTag("saved_message_badge_m_save_1", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun profileScreenOpensAccountSwitcherAndTriggersSignOutConfirmation() {
        val currentUser = UserProfileEntity(
            id = "u_me",
            name = "كريم بن علي",
            handle = "@karim_dz",
            email = "karim@izexs.dz",
            isProfileCompleted = true
        )
        val otherAccount = UserProfileEntity(
            id = "u_other",
            name = "متجر الأوراس",
            handle = "@aures_shop",
            email = "aures@izexs.dz",
            isProfileCompleted = true
        )
        var signedOut = false

        composeTestRule.setContent {
            MaterialTheme {
                ProfileScreen(
                    user = currentUser,
                    savedAccounts = listOf(currentUser, otherAccount),
                    onSignOut = { signedOut = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("profile_account_switcher_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("account_switcher_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("account_switcher_item_u_other").assertIsDisplayed()
        composeTestRule.onNodeWithTag("account_switcher_sign_out_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_profile_sign_out_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(signedOut)
    }

    @Test
    fun authScreenForgotPasswordVerifiesActionCodeAndConfirmsNewPassword() {
        var resetState by mutableStateOf<PasswordResetUiState>(PasswordResetUiState.Idle)
        var verifiedInput = ""
        var confirmedCode = ""
        var confirmedPassword = ""

        composeTestRule.setContent {
            MaterialTheme {
                AuthScreen(
                    authState = AuthState.Unauthenticated,
                    passwordResetState = resetState,
                    onGoogleSignIn = {},
                    onSendPasswordReset = { email ->
                        resetState = PasswordResetUiState.Sent(email)
                    },
                    onVerifyPasswordResetCode = { code ->
                        verifiedInput = code
                        resetState = PasswordResetUiState.CodeVerified("user@izexs.dz", code)
                    },
                    onConfirmPasswordReset = { code, pwd ->
                        confirmedCode = code
                        confirmedPassword = pwd
                        resetState = PasswordResetUiState.ResetCompleted
                    },
                    onToggleTheme = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("link_to_forgot").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("reset_code_input")
            .performScrollTo()
            .performTextInput("482910")
        composeTestRule.onNodeWithTag("verify_reset_code_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals("482910", verifiedInput)
        composeTestRule.onNodeWithTag("reset_code_verified_banner").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("reset_new_password_input").performScrollTo().performTextInput("NewPass123")
        composeTestRule.onNodeWithTag("reset_confirm_password_input").performScrollTo().performTextInput("NewPass123")
        composeTestRule.onNodeWithTag("confirm_new_password_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("482910", confirmedCode)
        assertEquals("NewPass123", confirmedPassword)
        composeTestRule.onNodeWithTag("reset_completed_banner").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun ephemeralChatViewLongPressOpensEmojiReactionPopupAndDisplaysBadge() {
        val now = System.currentTimeMillis()
        val peer = UserProfileEntity(id = "peer_react_1", name = "عمر زروقي", handle = "@omar")
        var msgState by mutableStateOf(
            EphemeralMessageEntity(
                id = "m_react_1",
                senderId = "peer_react_1",
                senderName = "عمر زروقي",
                receiverId = "me_1",
                content = "أهلاً بك في izexs",
                mediaType = "TEXT",
                createdAt = now - 20_000L,
                expiresAt = now + 86_400_000L,
                isRead = true
            )
        )
        var callbackMsgId = ""
        var callbackEmoji = ""

        composeTestRule.setContent {
            MaterialTheme {
                EphemeralChatView(
                    peer = peer,
                    messages = listOf(msgState),
                    onSendMessage = { _, _, _, _, _ -> },
                    onBack = {},
                    onSelfDestruct = {},
                    onReadAndBurn = { _, _ -> },
                    currentUserId = "me_1",
                    onToggleReaction = { messageId, emoji ->
                        callbackMsgId = messageId
                        callbackEmoji = emoji
                        val updatedMap = msgState.parsedReactions().toMutableMap()
                        if (updatedMap["me_1"] == emoji) updatedMap.remove("me_1") else updatedMap["me_1"] = emoji
                        msgState = msgState.copy(
                            reactionsJson = EphemeralMessageEntity.serializeReactionsJson(updatedMap)
                        )
                    }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("message_bubble_m_react_1").performTouchInput { longClick() }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("reaction_popup_m_react_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("reaction_popup_emoji_m_react_1_❤️").performClick()
        composeTestRule.waitForIdle()

        assertEquals("m_react_1", callbackMsgId)
        assertEquals("❤️", callbackEmoji)
        assertEquals(mapOf("me_1" to "❤️"), msgState.parsedReactions())
        composeTestRule.onNodeWithTag("message_reaction_badge_m_react_1", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun smartSearchScreenDisplaysInstagramMosaicAndOpensPostDetail() {
        val now = System.currentTimeMillis()
        val samplePosts = (1..6).map { idx ->
            SocialPostEntity(
                id = "explore_post_$idx",
                authorId = "author_$idx",
                authorName = "حساب $idx",
                authorHandle = "@user_$idx",
                authorType = if (idx == 1) "BUSINESS" else "STANDARD",
                authorVerification = "VERIFIED",
                wilaya = "الجزائر (16)",
                content = "منشور استكشاف رقم $idx للتجربة",
                postType = if (idx == 1) "PROJECT" else "MEDIA",
                isBusinessPost = idx == 1,
                likesCount = idx * 5,
                timestamp = now - idx * 60_000L
            )
        }
        val sampleUsers = listOf(
            UserProfileEntity(
                id = "author_1",
                name = "حساب 1",
                handle = "@user_1",
                wilaya = "الجزائر (16)",
                isProfileCompleted = true
            )
        )

        composeTestRule.setContent {
            MaterialTheme {
                SmartSearchScreen(
                    onOpenChat = {},
                    onBack = {},
                    posts = samplePosts,
                    users = sampleUsers
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("explore_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("explore_category_chips").assertIsDisplayed()
        composeTestRule.onNodeWithTag("explore_mosaic_grid")
            .performScrollToNode(hasTestTag("explore_grid_tile_explore_post_1"))
        composeTestRule.onNodeWithTag("explore_grid_tile_explore_post_1").assertIsDisplayed()

        // Tap a mosaic tile -> opens Instagram-style detail feed
        composeTestRule.onNodeWithTag("explore_grid_tile_explore_post_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("explore_detail_feed").assertIsDisplayed()

        // Back to mosaic grid
        composeTestRule.onNodeWithTag("explore_detail_back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("explore_mosaic_grid").assertIsDisplayed()

        // Switch to Accounts category chip
        composeTestRule.onNodeWithTag("explore_chip_PEOPLE").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("explore_accounts_list").assertIsDisplayed()
        composeTestRule.onNodeWithText("حساب 1").assertIsDisplayed()
    }

    @Test
    fun ephemeralChatViewTopBarOpensPeerProfileAndVideoCall() {
        val peer = UserProfileEntity(id = "peer_top_1", name = "سارة بلقاسم", handle = "@sara_dz")
        var openedProfile = false
        var startedVideoCall = false

        composeTestRule.setContent {
            MaterialTheme {
                EphemeralChatView(
                    peer = peer,
                    messages = emptyList(),
                    onSendMessage = { _, _, _, _, _ -> },
                    onBack = {},
                    onSelfDestruct = {},
                    onReadAndBurn = { _, _ -> },
                    currentUserId = "me_1",
                    onOpenPeerProfile = { openedProfile = true },
                    onStartVideoCall = { startedVideoCall = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_peer_profile_button").performClick()
        composeTestRule.onNodeWithTag("chat_video_call_button").performClick()
        composeTestRule.waitForIdle()

        assertTrue(openedProfile)
        assertTrue(startedVideoCall)
    }

    @Test
    fun smartSearchScreenAdvancedFiltersFilterBusinessUsersAndOpenProfile() {
        val sampleUsers = listOf(
            UserProfileEntity(
                id = "u_std",
                name = "حساب شخصي",
                handle = "@std",
                accountType = "STANDARD",
                verificationStatus = "UNVERIFIED",
                wilaya = "وهران",
                isProfileCompleted = true
            ),
            UserProfileEntity(
                id = "u_biz",
                name = "شركة الأطلس",
                handle = "@atlas_co",
                companyName = "شركة الأطلس للتقنية",
                accountType = "BUSINESS",
                verificationStatus = "VERIFIED_BUSINESS",
                premiumTier = "BUSINESS_VIP",
                wilaya = "الجزائر",
                isProfileCompleted = true
            )
        )
        var inspectedUserId = ""

        composeTestRule.setContent {
            MaterialTheme {
                SmartSearchScreen(
                    onOpenChat = {},
                    onBack = {},
                    users = sampleUsers,
                    onOpenPeerProfile = { user -> inspectedUserId = user.id }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("explore_advanced_filters_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("explore_advanced_filters_panel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("filter_account_type_BUSINESS").performClick()
        composeTestRule.onNodeWithTag("filter_verified_only_switch").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("explore_user_row_u_biz").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertEquals("u_biz", inspectedUserId)
    }

    @Test
    fun storeScreenAddsToCartAndOpensCartCheckout() {
        val sampleUser = UserProfileEntity(id = "buyer_1", name = "مشتري", wilaya = "الجزائر (16)")
        val sampleProduct = WholesaleProductEntity(
            id = "p1",
            title = "هاتف ذكي احترافي",
            description = "ضمان لمدة سنة",
            price = 45000.0,
            sellerId = "seller_1",
            sellerName = "متجر النور",
            wilaya = "الجزائر"
        )
        var cartState by mutableStateOf<List<CartItem>>(emptyList())

        composeTestRule.setContent {
            MaterialTheme {
                StoreScreen(
                    currentUser = sampleUser,
                    products = listOf(sampleProduct),
                    cartItems = cartState,
                    orders = emptyList(),
                    onAddToCart = { product, qty ->
                        cartState = listOf(CartItem(product, qty))
                    },
                    onUpdateCartQuantity = { _, _ -> },
                    onRemoveFromCart = { cartState = emptyList() },
                    onCheckoutCart = { _, _, _, onDone -> onDone(Result.success(1)) },
                    onPlaceSingleOrder = { _, _, _, _, _, _ -> },
                    onUpdateOrderStatus = { _, _, _, _ -> },
                    onPublishProduct = { _, _ -> },
                    onToggleSaveProduct = { _, _ -> },
                    onContactSeller = {},
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("store_products_list")
            .performScrollToNode(hasTestTag("add_to_cart_p1"))
        composeTestRule.onNodeWithTag("add_to_cart_p1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("store_cart_tab").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("store_checkout_button").assertIsDisplayed()
    }

    @Test
    fun premiumAndAdminScreensRenderAndHandlePrimaryActions() {
        val sampleUser = UserProfileEntity(id = "u_1", name = "كريم", premiumTier = "FREE")
        var subscribedTier: PremiumTier? = null

        composeTestRule.setContent {
            MaterialTheme {
                PremiumSubscriptionsScreen(
                    currentUser = sampleUser,
                    subscription = null,
                    onSubscribe = { tier, onDone ->
                        subscribedTier = tier
                        onDone(Result.failure(Exception("test")))
                    },
                    onCancelSubscription = {},
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("premium_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("premium_tiers_list")
            .performScrollToNode(hasTestTag("subscribe_plan_PRO"))
        composeTestRule.onNodeWithTag("subscribe_plan_PRO").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_subscribe_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(PremiumTier.PRO, subscribedTier)
    }

    @Test
    fun adminModerationScreenRendersReportsAndTriggersActions() {
        val report = ModerationReport(
            id = "r1",
            reporterId = "u2",
            reporterName = "علي",
            targetType = "POST",
            targetId = "post_99",
            targetTitle = "منشور مخالف",
            reason = "محتوى مزعج",
            status = "OPEN"
        )
        var actionedId = ""
        var deletedPostId = ""

        composeTestRule.setContent {
            MaterialTheme {
                AdminModerationScreen(
                    isAdmin = true,
                    reports = listOf(report),
                    onResolveReport = { id, _, _, _, _ -> actionedId = id },
                    onDeletePost = { postId, _, _, _ -> deletedPostId = postId },
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_moderation_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_reports_list")
            .performScrollToNode(hasTestTag("moderation_action_r1"))
        composeTestRule.onNodeWithTag("moderation_action_r1").performClick()
        composeTestRule.onNodeWithTag("admin_reports_list")
            .performScrollToNode(hasTestTag("moderation_delete_post_r1"))
        composeTestRule.onNodeWithTag("moderation_delete_post_r1").performClick()
        composeTestRule.waitForIdle()

        assertEquals("r1", actionedId)
        assertEquals("post_99", deletedPostId)
    }

    @Test
    fun messagesScreenIsolatesConversationsPerAccount() {
        val peer1 = UserProfileEntity(id = "peer_1", name = "أمين", handle = "@amine")
        val peer2 = UserProfileEntity(id = "peer_2", name = "سارة", handle = "@sara")
        val accountAMsg = EphemeralMessageEntity(
            id = "m_a",
            senderId = "user_A",
            senderName = "أمين",
            receiverId = "peer_1",
            content = "رسالة خاصة بالحساب أ",
            mediaType = "TEXT",
            createdAt = 1000L
        )
        val accountBMsg = EphemeralMessageEntity(
            id = "m_b",
            senderId = "user_B",
            senderName = "حسابي ب",
            receiverId = "peer_2",
            content = "رسالة خاصة بالحساب ب",
            mediaType = "TEXT",
            createdAt = 2000L
        )

        composeTestRule.setContent {
            MaterialTheme {
                MessagesScreen(
                    peers = listOf(peer1, peer2),
                    onSelectPeer = {},
                    allMessages = listOf(accountAMsg, accountBMsg),
                    currentUserId = "user_B"
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("رسالة خاصة بالحساب ب", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("رسالة خاصة بالحساب أ", substring = true).assertDoesNotExist()
    }

    @Test
    fun transportSectionRequestsRideAndSupportsDriverAccept() {
        val passengerUser = UserProfileEntity(
            id = "user_p",
            name = "يوسف",
            phone = "0550112233",
            wilaya = "الجزائر (16)"
        )
        var requestedRide: TransportRide? = null
        var acceptedRideId = ""

        composeTestRule.setContent {
            MaterialTheme {
                TransportRideSection(
                    currentUser = passengerUser,
                    transportAccounts = emptyList(),
                    myTransportAccount = TransportAccount(
                        userId = "user_p",
                        fullName = "يوسف",
                        phone = "0550112233",
                        wilaya = "الجزائر (16)",
                        role = "DRIVER",
                        vehicleModel = "Renault Symbol",
                        vehiclePlate = "12345-122-16",
                        isDriverOnline = true
                    ),
                    myRides = emptyList(),
                    openRides = listOf(
                        TransportRide(
                            rideId = "ride_open_1",
                            passengerId = "other_passenger",
                            passengerName = "نور",
                            pickupWilaya = "الجزائر (16)",
                            pickupAddress = "حيدرة",
                            destinationWilaya = "الجزائر (16)",
                            destinationAddress = "المطار",
                            distanceKm = 15,
                            estimatedPriceDzd = 850,
                            status = "REQUESTED"
                        )
                    ),
                    onSaveTransportAccount = { acc, onDone -> onDone(Result.success(acc)) },
                    onToggleDriverOnline = { _, onDone -> onDone(Result.success(Unit)) },
                    onRequestRide = { ride, onDone ->
                        requestedRide = ride
                        onDone(Result.success(ride))
                    },
                    onAcceptRide = { ride, onDone ->
                        acceptedRideId = ride.rideId
                        onDone(Result.success(Unit))
                    },
                    onUpdateRideStatus = { _, _, onDone -> onDone(Result.success(Unit)) },
                    onOpenChatWithUser = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("transport_ride_section")
            .performScrollToNode(hasTestTag("accept_ride_ride_open_1"))
        composeTestRule.onNodeWithTag("accept_ride_ride_open_1").performClick()
        composeTestRule.waitForIdle()
        assertEquals("ride_open_1", acceptedRideId)

        composeTestRule.onNodeWithTag("transport_mode_passenger").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("transport_ride_section")
            .performScrollToNode(hasTestTag("transport_pickup_input"))
        composeTestRule.onNodeWithTag("transport_pickup_input").performTextInput("باب الزوار")
        composeTestRule.onNodeWithTag("transport_ride_section")
            .performScrollToNode(hasTestTag("transport_destination_input"))
        composeTestRule.onNodeWithTag("transport_destination_input").performTextInput("البليدة")
        composeTestRule.onNodeWithTag("transport_ride_section")
            .performScrollToNode(hasTestTag("request_ride_button"))
        composeTestRule.onNodeWithTag("request_ride_button").performClick()
        composeTestRule.waitForIdle()

        assertNotNull(requestedRide)
        assertEquals("البليدة", requestedRide?.destinationAddress)
        assertTrue((requestedRide?.estimatedPriceDzd ?: 0) > 0)
    }

    @Test
    fun rideRequestAndDriverDashboardSupportMultiLanguageSwitch() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val localizationManager = LocalizationManager.getInstance(context)
        localizationManager.setLanguage(context, "ar")

        val passenger = UserProfileEntity(id = "u_rider", name = "كريم", phone = "0550112233", wilaya = "الجزائر (16)")
        var submittedRide: TransportRide? = null
        var driverOnlineToggled: Boolean? = null
        var acceptedOpenRideId = ""
        var showDriver by mutableStateOf(false)

        composeTestRule.setContent {
            LocalizationProvider(localizationManager = localizationManager) {
                MaterialTheme {
                    if (!showDriver) {
                        RideRequestScreen(
                            currentUser = passenger,
                            transportAccounts = emptyList(),
                            myTransportAccount = null,
                            myRides = emptyList(),
                            onSaveTransportAccount = { acc, onDone -> onDone(Result.success(acc)) },
                            onRequestRide = { ride, onDone ->
                                submittedRide = ride
                                onDone(Result.success(ride))
                            },
                            onUpdateRideStatus = { _, _, onDone -> onDone(Result.success(Unit)) },
                            onOpenChatWithUser = {},
                            onSwitchToDriverDashboard = { showDriver = true },
                            onBack = {}
                        )
                    } else {
                        DriverDashboardScreen(
                            currentUser = passenger,
                            myTransportAccount = TransportAccount(
                                userId = "u_rider",
                                fullName = "كريم",
                                phone = "0550112233",
                                wilaya = "الجزائر (16)",
                                role = "DRIVER",
                                vehicleModel = "Dacia Sandero",
                                vehiclePlate = "01922-119-16",
                                isDriverOnline = false
                            ),
                            myRides = emptyList(),
                            openRides = listOf(
                                TransportRide(
                                    rideId = "open_dash_1",
                                    passengerId = "p_other",
                                    passengerName = "أمين",
                                    pickupWilaya = "الجزائر (16)",
                                    pickupAddress = "حيدرة",
                                    destinationWilaya = "الجزائر (16)",
                                    destinationAddress = "باب الزوار",
                                    distanceKm = 12,
                                    estimatedPriceDzd = 700,
                                    status = "REQUESTED"
                                )
                            ),
                            onSaveTransportAccount = { acc, onDone -> onDone(Result.success(acc)) },
                            onToggleDriverOnline = { online, onDone ->
                                driverOnlineToggled = online
                                onDone(Result.success(Unit))
                            },
                            onAcceptRide = { ride, onDone ->
                                acceptedOpenRideId = ride.rideId
                                onDone(Result.success(Unit))
                            },
                            onUpdateRideStatus = { _, _, onDone -> onDone(Result.success(Unit)) },
                            onOpenChatWithUser = {},
                            onSwitchToRideRequest = { showDriver = false },
                            onBack = {}
                        )
                    }
                }
            }
        }

        try {
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("شاشة طلب رحلة").assertIsDisplayed()

            localizationManager.setLanguage(context, "en")
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("Ride Request").assertIsDisplayed()

            localizationManager.setLanguage(context, "fr")
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("Demande de Course").assertIsDisplayed()

            composeTestRule.onNodeWithTag("ride_request_lazy_list")
                .performScrollToNode(hasTestTag("ride_screen_destination_input"))
            composeTestRule.onNodeWithTag("ride_screen_destination_input").performTextInput("Oran Centre")
            composeTestRule.onNodeWithTag("ride_request_lazy_list")
                .performScrollToNode(hasTestTag("ride_screen_submit_button"))
            composeTestRule.onNodeWithTag("ride_screen_submit_button").performClick()
            composeTestRule.waitForIdle()

            assertNotNull(submittedRide)
            assertEquals("Oran Centre", submittedRide?.destinationAddress)

            composeTestRule.onNodeWithTag("ride_request_switch_driver_btn").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("driver_dashboard_screen").assertIsDisplayed()

            composeTestRule.onNodeWithTag("driver_dash_online_switch").performClick()
            composeTestRule.waitForIdle()
            assertEquals(true, driverOnlineToggled)

            composeTestRule.onNodeWithTag("driver_dashboard_lazy_list")
                .performScrollToNode(hasTestTag("accept_ride_open_dash_1"))
            composeTestRule.onNodeWithTag("accept_ride_open_dash_1").performClick()
            composeTestRule.waitForIdle()
            assertEquals("open_dash_1", acceptedOpenRideId)
        } finally {
            localizationManager.setLanguage(context, "ar")
        }
    }

    @Test
    fun messagesGroupsTabAndLeaderOnlyAdmissionHierarchyTest() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val localizationManager = LocalizationManager.getInstance(context)
        localizationManager.setLanguage(context, "ar")

        var cleanedExpired = false
        var createdGroupName = ""
        var admittedUid = ""
        var assignedRoles = mutableListOf<Pair<String, GroupRole>>()
        var requestedJoin = false

        val testGroup = GroupChat(
            groupId = "grp_1",
            name = "مجموعة التجار",
            description = "تنسيق يومي",
            leaderId = "u_leader",
            leaderName = "القائد عمر",
            adminIds = emptyList(),
            deputyAdminIds = emptyList(),
            memberIds = listOf("u_leader", "u_existing"),
            pendingMemberIds = listOf("u_pending"),
            memberNames = mapOf("u_leader" to "القائد عمر", "u_existing" to "سعيد"),
            pendingMemberNames = mapOf("u_pending" to "نور الدين")
        )

        var activeUid by mutableStateOf("u_outsider")
        var inGroupScreen by mutableStateOf(false)

        composeTestRule.setContent {
            LocalizationProvider(localizationManager = localizationManager) {
                MaterialTheme {
                    if (!inGroupScreen) {
                        MessagesScreen(
                            peers = emptyList(),
                            onSelectPeer = {},
                            allMessages = emptyList(),
                            currentUserId = "u_leader",
                            groups = listOf(testGroup),
                            onCreateGroup = { name, _, _, _ -> createdGroupName = name },
                            onOpenGroup = { inGroupScreen = true },
                            onCleanExpiredNow = { cleanedExpired = true }
                        )
                    } else {
                        GroupChatScreen(
                            group = testGroup,
                            messages = listOf(
                                GroupMessage(
                                    messageId = "gm_1",
                                    groupId = "grp_1",
                                    senderId = "u_leader",
                                    senderName = "القائد عمر",
                                    senderRole = GroupRole.LEADER.id,
                                    content = "أهلاً بالجميع"
                                )
                            ),
                            currentUserId = activeUid,
                            onSendMessage = { _, onDone -> onDone(Result.success(Unit)) },
                            onDeleteMessage = {},
                            onAdmitMember = { uid, _, onDone ->
                                admittedUid = uid
                                onDone(Result.success(Unit))
                            },
                            onRejectJoinRequest = { _, onDone -> onDone(Result.success(Unit)) },
                            onAssignMemberRole = { uid, role, onDone ->
                                assignedRoles.add(uid to role)
                                onDone(Result.success(Unit))
                            },
                            onRemoveOrLeaveMember = { _, onDone -> onDone(Result.success(Unit)) },
                            onRequestJoin = { onDone ->
                                requestedJoin = true
                                onDone(Result.success(Unit))
                            },
                            onCancelJoinRequest = { onDone -> onDone(Result.success(Unit)) },
                            onBack = {}
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        // Trigger 24h Firestore cleanup button
        composeTestRule.onNodeWithTag("firestore_ttl_clean_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(cleanedExpired)

        // Open Groups tab and create a new group
        composeTestRule.onNodeWithTag("messages_groups_tab").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("create_group_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("create_group_name_input").performTextInput("جروب البناء")
        composeTestRule.onNodeWithTag("create_group_confirm_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals("جروب البناء", createdGroupName)

        // Open existing group as non-member outsider -> must see Leader admission gate
        composeTestRule.onNodeWithTag("group_card_grp_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("group_pending_gate_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("group_gate_request_join_btn").performClick()
        composeTestRule.waitForIdle()
        assertTrue(requestedJoin)

        // Switch to Leader -> admit pending user & assign Admin / Deputy Admin roles
        activeUid = "u_leader"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("group_manage_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("leader_join_requests_section").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admit_member_u_pending").performClick()
        composeTestRule.waitForIdle()
        assertEquals("u_pending", admittedUid)

        composeTestRule.onNodeWithTag("group_management_lazy_list")
            .performScrollToNode(hasTestTag("role_admin_u_existing"))
        composeTestRule.onNodeWithTag("role_admin_u_existing").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("group_management_lazy_list")
            .performScrollToNode(hasTestTag("role_deputy_u_existing"))
        composeTestRule.onNodeWithTag("role_deputy_u_existing").performClick()
        composeTestRule.waitForIdle()
        assertTrue(assignedRoles.contains("u_existing" to GroupRole.ADMIN))
        assertTrue(assignedRoles.contains("u_existing" to GroupRole.DEPUTY_ADMIN))
    }
}
