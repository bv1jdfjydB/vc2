package com.example

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.entities.EphemeralMessageEntity
import com.example.data.local.entities.UserProfileEntity
import com.example.data.model.DailySnap
import com.example.data.model.NotificationType
import com.example.data.repository.AppRepository
import com.example.service.FirestoreService
import com.example.ui.components.EphemeralChatView
import com.example.ui.components.EphemeralMessageBubble
import com.example.ui.components.PostComment
import com.example.ui.components.PostCommentsModal
import com.example.util.VoiceMessagePlayerManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VoiceReactionsAndThreadedCommentsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun voiceMessageShowsInlineEmojiReactionsAndCyclesPlaybackSpeed() {
        val peer = UserProfileEntity(id = "peer_v1", name = "كريم صوتي", handle = "@karim_v")
        val now = System.currentTimeMillis()
        var voiceMessage by mutableStateOf(
            EphemeralMessageEntity(
                id = "voice_msg_1",
                senderId = "peer_v1",
                senderName = "كريم صوتي",
                receiverId = "me_1",
                content = "رسالة صوتية",
                mediaType = "VOICE",
                audioUrl = "https://example.com/voice.m4a",
                durationMs = 12_000L,
                waveform = "[20,45,70,35,60]",
                createdAt = now,
                expiresAt = now + 86_400_000L
            )
        )
        val callbackEvents = mutableListOf<Pair<String, String>>()

        composeTestRule.setContent {
            MaterialTheme {
                EphemeralChatView(
                    peer = peer,
                    messages = listOf(voiceMessage),
                    onSendMessage = { _, _, _, _, _ -> },
                    onBack = {},
                    onSelfDestruct = {},
                    onReadAndBurn = { _, _ -> },
                    currentUserId = "me_1",
                    onToggleReaction = { msgId, emoji ->
                        callbackEvents.add(msgId to emoji)
                        val updated = voiceMessage.parsedReactions().toMutableMap()
                        if (updated["me_1"] == emoji) updated.remove("me_1") else updated["me_1"] = emoji
                        voiceMessage = voiceMessage.copy(
                            reactionsJson = EphemeralMessageEntity.serializeReactionsJson(updated)
                        )
                    }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("voice_inline_reactions_voice_msg_1", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_speed_button_voice_msg_1", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("1x").assertIsDisplayed()

        // Tap inline fire reaction -> adds reaction & displays badge
        composeTestRule.onNodeWithTag("voice_inline_reaction_voice_msg_1_🔥", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("voice_msg_1" to "🔥"), callbackEvents)
        assertEquals(mapOf("me_1" to "🔥"), voiceMessage.parsedReactions())
        composeTestRule.onNodeWithTag("message_reaction_badge_voice_msg_1", useUnmergedTree = true).assertIsDisplayed()

        // Tap inline fire reaction again -> toggles reaction off cleanly
        composeTestRule.onNodeWithTag("voice_inline_reaction_voice_msg_1_🔥", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        assertTrue(voiceMessage.parsedReactions().isEmpty())

        // Cycle playback speed: 1x -> 1.25x -> 1.5x -> 2x -> 1x
        composeTestRule.onNodeWithTag("voice_speed_button_voice_msg_1", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("1.25x").assertIsDisplayed()

        composeTestRule.onNodeWithTag("voice_speed_button_voice_msg_1", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("1.5x").assertIsDisplayed()

        composeTestRule.onNodeWithTag("voice_speed_button_voice_msg_1", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("2x").assertIsDisplayed()

        composeTestRule.onNodeWithTag("voice_speed_button_voice_msg_1", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("1x").assertIsDisplayed()
    }

    @Test
    fun activeVoiceBubbleShowsDirectSpeedChipsAndUpdatesSelection() {
        val voiceMessage = EphemeralMessageEntity(
            id = "voice_msg_active",
            senderId = "me_1",
            senderName = "أنا",
            receiverId = "peer_2",
            content = "رسالة صوتية",
            mediaType = "VOICE",
            audioUrl = "https://example.com/v2.m4a",
            durationMs = 9_000L
        )
        var selectedSpeed by mutableStateOf(1.0f)

        composeTestRule.setContent {
            MaterialTheme {
                EphemeralMessageBubble(
                    message = voiceMessage,
                    isMe = true,
                    isActiveVoiceTrack = true,
                    isPlayingVoice = true,
                    voicePositionMs = 2_000L,
                    voiceDurationMs = 9_000L,
                    voicePlaybackSpeed = selectedSpeed,
                    onSelectVoiceSpeed = { selectedSpeed = it },
                    onSelfDestruct = {},
                    onReadAndBurn = { _ -> }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("voice_speed_chips_voice_msg_active", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_speed_chip_voice_msg_active_1_5x", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1.5f, selectedSpeed, 0.01f)
        assertEquals("1.5x", VoiceMessagePlayerManager.formatSpeedLabel(selectedSpeed))
    }

    @Test
    fun postCommentsModalSupportsThreadedRepliesBannerCancelAndToggle() {
        val rootComment = PostComment(
            id = "c_root",
            authorId = "u_sara",
            authorName = "سارة",
            content = "شرح رائع جداً!",
            createdAt = 1000L
        )
        var commentsList by mutableStateOf(listOf(rootComment))
        var capturedParentId = ""
        var capturedReplyTo = ""
        var capturedContent = ""

        composeTestRule.setContent {
            MaterialTheme {
                PostCommentsModal(
                    postId = "post_thread_1",
                    comments = commentsList,
                    onAddComment = { text ->
                        commentsList = commentsList + PostComment(
                            id = "c_top_${commentsList.size}",
                            authorName = "أنا",
                            content = text,
                            createdAt = 3000L
                        )
                    },
                    onAddReply = { parentId, replyToName, content ->
                        capturedParentId = parentId
                        capturedReplyTo = replyToName
                        capturedContent = content
                        commentsList = commentsList + PostComment(
                            id = "c_reply_1",
                            authorId = "u_me",
                            authorName = "أنا",
                            content = content,
                            parentCommentId = parentId,
                            replyToAuthorName = replyToName,
                            createdAt = 2000L
                        )
                    },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        // Tap Reply -> replying banner appears and can be canceled
        composeTestRule.onNodeWithTag("reply_comment_button_c_root", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("replying_to_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("جاري الرد على سارة").assertIsDisplayed()

        composeTestRule.onNodeWithTag("cancel_reply_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("replying_to_banner").assertDoesNotExist()

        // Tap Reply again and submit a reply
        composeTestRule.onNodeWithTag("reply_comment_button_c_root", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("comment_input_field").performTextInput("شكراً جزيلاً سارة")
        composeTestRule.onNodeWithTag("send_comment_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("c_root", capturedParentId)
        assertEquals("سارة", capturedReplyTo)
        assertEquals("شكراً جزيلاً سارة", capturedContent)
        composeTestRule.onNodeWithTag("comments_lazy_column")
            .performScrollToNode(hasTestTag("comment_row_c_reply_1"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("رد على سارة", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("شكراً جزيلاً سارة").assertIsDisplayed()

        // Collapse and expand thread replies
        composeTestRule.onNodeWithTag("comments_lazy_column")
            .performScrollToNode(hasTestTag("comment_row_c_root"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("toggle_replies_button_c_root", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("شكراً جزيلاً سارة").assertDoesNotExist()

        composeTestRule.onNodeWithTag("toggle_replies_button_c_root", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("comments_lazy_column")
            .performScrollToNode(hasTestTag("comment_row_c_reply_1"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("شكراً جزيلاً سارة").assertIsDisplayed()
    }

    @Test
    fun appRepositorySyncsRemoteCommentsAndInteractionNotifications() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = AppDatabase.getDatabase(context)
        val repository = AppRepository(
            userDao = db.userDao(),
            messageDao = db.messageDao(),
            voiceRoomDao = db.voiceRoomDao(),
            socialFeedDao = db.socialFeedDao(),
            kycDao = db.kycDao(),
            wholesaleProductDao = db.wholesaleProductDao(),
            firestoreService = FirestoreService.getInstance(context),
            savedPostDao = db.savedPostDao()
        )
        repository.clearSessionStateOnSignOut()

        // 1. Remote comments + replies sync & comment like
        val remoteRoot = PostComment(
            id = "rc_1",
            authorId = "u_other",
            authorName = "أمين",
            content = "منشور مفيد",
            likesCount = 2,
            isLiked = false,
            createdAt = 1000L
        )
        val remoteReply = PostComment(
            id = "rc_2",
            authorId = "u_me",
            authorName = "أنا",
            content = "بارك الله فيك",
            parentCommentId = "rc_1",
            replyToAuthorId = "u_other",
            replyToAuthorName = "أمين",
            createdAt = 2000L
        )
        repository.syncRemotePostComments("post_sync_1", listOf(remoteReply, remoteRoot))

        val synced = repository.postComments.first()["post_sync_1"].orEmpty()
        assertEquals(2, synced.size)
        assertEquals("rc_1", synced.first { it.id == "rc_2" }.parentCommentId)

        val prevLiked = repository.toggleCommentLike("post_sync_1", "rc_1")
        assertEquals(false, prevLiked)
        val afterLike = repository.postComments.first()["post_sync_1"].orEmpty().first { it.id == "rc_1" }
        assertTrue(afterLike.isLiked)
        assertEquals(3, afterLike.likesCount)

        // 2. Message + Reaction + Daily Snap + Follower notifications
        val users = listOf(
            UserProfileEntity(id = "u_other", name = "أمين بن علي", handle = "@amine")
        )
        val sentWithReaction = EphemeralMessageEntity(
            id = "m_sent_1",
            senderId = "u_me",
            senderName = "أنا",
            receiverId = "u_other",
            content = "رسالتي الصوتية",
            mediaType = "VOICE",
            reactionsJson = """{"u_other":"❤️"}""",
            createdAt = 5000L
        )
        repository.syncMessageNotifications("u_me", listOf(sentWithReaction), users)

        val now = System.currentTimeMillis()
        val ownSnap = DailySnap(
            snapId = "snap_own_1",
            authorId = "u_me",
            authorName = "أنا",
            reactions = mapOf("u_other" to "🔥"),
            createdAt = now - 60_000L,
            expiresAt = now + 3_600_000L
        )
        repository.syncDailySnapReactionNotifications("u_me", listOf(ownSnap), users)

        // Baseline followers -> no spam, then new follower triggers notification
        repository.syncFollowerNotifications("u_me", emptySet(), users)
        repository.syncFollowerNotifications("u_me", setOf("u_other"), users)

        val notifs = repository.notifications.first()
        assertTrue(notifs.any { it.id == "msg_react_m_sent_1_u_other" && it.message.contains("❤️") })
        assertTrue(notifs.any { it.id == "snap_react_snap_own_1_u_other" && it.message.contains("🔥") })
        val followerNotif = notifs.firstOrNull { it.id == "follower_notif_u_me_u_other" }
        assertTrue(followerNotif != null && followerNotif.type == NotificationType.FRIEND_REQUEST)
        assertFalse(followerNotif!!.isRead)
    }
}
