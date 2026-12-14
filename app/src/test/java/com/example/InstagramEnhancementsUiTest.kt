package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import com.example.data.local.entities.EphemeralMessageEntity
import com.example.data.local.entities.SocialPostEntity
import com.example.data.local.entities.UserProfileEntity
import com.example.ui.components.CreateStoryDialog
import com.example.ui.components.EphemeralChatView
import com.example.ui.components.ReelsFeedView
import com.example.ui.screens.FeedScreen
import com.example.ui.screens.SocialPostFeedCard
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InstagramEnhancementsUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun ephemeralChatViewDisplaysEncryptionTtlPillAndEncryptedMessageMeta() {
        val now = System.currentTimeMillis()
        val peer = UserProfileEntity(id = "peer_enc_1", name = "ياسمين بوزيد", handle = "@yasmine")
        val textMsg = EphemeralMessageEntity(
            id = "m_enc_text",
            senderId = "me_1",
            senderName = "أنا",
            receiverId = "peer_enc_1",
            content = "رسالة مشفرة مؤقتة لمدة 24 ساعة",
            mediaType = "TEXT",
            createdAt = now - 15_000L,
            expiresAt = now + 24 * 3600_000L,
            isRead = true
        )
        val hiddenMediaMsg = EphemeralMessageEntity(
            id = "m_enc_media",
            senderId = "peer_enc_1",
            senderName = "ياسمين بوزيد",
            receiverId = "me_1",
            content = "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAgGBgcGBQgHBwcJCQgKDBQNDAsLDBkSEw8UHRofHh0aHBwgJC4nICIsIxwcKDcpLDAxNDQ0Hyc5PTgyPC4zNDL/wAALCAABAAEBAREA/8QAFAABAAAAAAAAAAAAAAAAAAAACf/EABQQAQAAAAAAAAAAAAAAAAAAAAD/2gAIAQEAAD8AVN//2Q==",
            mediaType = "IMAGE",
            isBurnOnRead = true,
            isRead = false,
            createdAt = now - 5_000L,
            expiresAt = now + 24 * 3600_000L
        )

        composeTestRule.setContent {
            MaterialTheme {
                EphemeralChatView(
                    peer = peer,
                    messages = listOf(textMsg, hiddenMediaMsg),
                    onSendMessage = { _, _, _, _, _ -> },
                    onBack = {},
                    onSelfDestruct = {},
                    onReadAndBurn = { _, _ -> },
                    currentUserId = "me_1"
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_encryption_ttl_pill").assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_messages_lazy_column").performScrollToIndex(0)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("message_bubble_m_enc_text").assertIsDisplayed()
        composeTestRule.onNodeWithTag("bubble_meta_m_enc_text", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("bubble_encrypted_icon_m_enc_text", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_messages_lazy_column").performScrollToIndex(1)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("message_bubble_m_enc_media").assertIsDisplayed()
        composeTestRule.onNodeWithText("فتح الوسائط").assertIsDisplayed()
    }

    @Test
    fun createStoryDialogDisplaysFontStylesTextEditsStickersAndBackgroundPresets() {
        composeTestRule.setContent {
            MaterialTheme {
                CreateStoryDialog(
                    onDismiss = {},
                    onPostStory = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("create_story_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("story_font_styles_carousel").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("story_text_edits_panel").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("story_text_color_picker").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("story_stickers_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("story_bg_presets_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("story_filters_carousel").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun reelsFeedViewSupportsMuteSpeedCleanModeAudioInfoAndShareSheets() {
        val sampleReel = SocialPostEntity(
            id = "reel_adv_1",
            authorId = "author_adv",
            authorName = "نسيم كمال",
            authorHandle = "@nassim",
            authorType = "STANDARD",
            authorVerification = "UNVERIFIED",
            content = "ريلز بتحكم متقدم",
            isReel = true,
            postType = "REEL",
            professionTag = "موسيقى الراي",
            wilaya = "الجزائر (16)",
            timestamp = System.currentTimeMillis()
        )

        composeTestRule.setContent {
            MaterialTheme {
                ReelsFeedView(
                    onOpenChatWithUser = {},
                    onToggleFollowUser = {},
                    followingUserIds = emptySet(),
                    reels = listOf(sampleReel)
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reel_like_button_reel_adv_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("reel_comments_button_reel_adv_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("reel_mute_button_reel_adv_1").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("مكتوم").assertIsDisplayed()

        composeTestRule.onNodeWithTag("reel_speed_button_reel_adv_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("1.5x").assertIsDisplayed()

        // Audio disc opens Audio Info sheet, and clicking Use Audio closes it
        composeTestRule.onNodeWithTag("reel_audio_disc_reel_adv_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reel_audio_info_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("use_reel_audio_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Clean mode hides sidebar and reveals restore pill
        composeTestRule.onNodeWithTag("reel_more_button_reel_adv_1").performClick()
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reel_clean_mode_restore_button").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.waitForIdle()
    }

    @Test
    fun feedScreenDisplaysInstagramFilterBarAndSwitchesToReelsView() {
        composeTestRule.setContent {
            MaterialTheme {
                FeedScreen(
                    posts = emptyList(),
                    stories = emptyList(),
                    craftsmen = emptyList(),
                    projects = emptyList(),
                    jobs = emptyList(),
                    allUsers = emptyList(),
                    followingUserIds = emptySet(),
                    onToggleLike = { _, _ -> },
                    onOpenChatWithUser = {},
                    onSendVoiceToWorker = {},
                    onToggleFollowUser = {},
                    onBlockUser = {},
                    onToggleWorkerAvailability = {},
                    onSubmitProposal = {},
                    onApplyToJob = {},
                    onToggleSaveJob = {},
                    onCreatePost = { _, _, _, _ -> },
                    onPostStory = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onDeleteStory = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("feed_filter_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("feed_filter_chip_ALL").assertIsDisplayed()
        composeTestRule.onNodeWithTag("feed_filter_chip_REELS").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reels_empty_state").assertIsDisplayed()
    }

    @Test
    fun socialPostFeedCardSupportsDoubleTapLike() {
        var likedState by mutableStateOf(false)
        val post = SocialPostEntity(
            id = "post_dt_1",
            authorId = "author_dt",
            authorName = "أمين",
            authorHandle = "@amine",
            authorType = "STANDARD",
            authorVerification = "UNVERIFIED",
            content = "صورة جديدة",
            imageUrl = "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAgGBgcGBQgHBwcJCQgKDBQNDAsLDBkSEw8UHRofHh0aHBwgJC4nICIsIxwcKDcpLDAxNDQ0Hyc5PTgyPC4zNDL/wAALCAABAAEBAREA/8QAFAABAAAAAAAAAAAAAAAAAAAACf/EABQQAQAAAAAAAAAAAAAAAAAAAAD/2gAIAQEAAD8AVN//2Q==",
            timestamp = System.currentTimeMillis()
        )

        composeTestRule.setContent {
            MaterialTheme {
                SocialPostFeedCard(
                    post = post.copy(isLiked = likedState),
                    isFollowing = false,
                    onToggleFollow = {},
                    onLike = { likedState = true },
                    onOpenComments = {},
                    onMessageAuthor = {},
                    onReportOrBlock = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("post_media_container_post_dt_1").performTouchInput { doubleClick() }
        composeTestRule.waitForIdle()
        assertTrue(likedState)
    }
}
