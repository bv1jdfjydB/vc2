package com.example

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.entities.StoryEntity
import com.example.data.model.FriendRequestItem
import com.example.ui.components.CreateStoryDialog
import com.example.ui.components.StoryFilter
import com.example.ui.components.StoryMediaHelper
import com.example.ui.viewmodel.computeMutualFriendIds
import com.example.ui.viewmodel.filterStoriesForFriends
import com.example.util.CryptoEncryptionManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MessagingAndStoriesFixTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun conversationE2EE_encryptsAndDecryptsAcrossDevicesWithoutPollutingLastError() {
        CryptoEncryptionManager.clearLastError()
        val secretText = "مرحباً! هذه رسالة مشفرة بين جهازين"

        val cipherText = CryptoEncryptionManager.encryptForConversation(
            plainText = secretText,
            senderId = "uid_alice",
            receiverId = "uid_bob"
        )
        assertTrue(cipherText.startsWith("E2EE2::"))
        assertTrue(CryptoEncryptionManager.isEncrypted(cipherText))
        assertFalse(cipherText.contains("مرحباً"))

        // Sender & recipient (in any parameter order) decrypt seamlessly
        val senderDecrypted = CryptoEncryptionManager.decryptResultForConversation(
            cipherText = cipherText,
            senderId = "uid_alice",
            receiverId = "uid_bob"
        )
        val recipientDecrypted = CryptoEncryptionManager.decryptResultForConversation(
            cipherText = cipherText,
            senderId = "uid_bob",
            receiverId = "uid_alice"
        )
        assertEquals(secretText, senderDecrypted.getOrNull())
        assertEquals(secretText, recipientDecrypted.getOrNull())

        // Unrelated user cannot decrypt
        val intruderAttempt = CryptoEncryptionManager.decryptResultForConversation(
            cipherText = cipherText,
            senderId = "uid_alice",
            receiverId = "uid_charlie"
        )
        assertTrue(intruderAttempt.isFailure)

        // Legacy incompatible E2EE:: payload fails cleanly WITHOUT triggering error Toast
        val legacyAttempt = CryptoEncryptionManager.decryptResultForConversation(
            cipherText = "E2EE::aW52YWxpZExlZ2FjeVBheWxvYWQ=",
            senderId = "uid_alice",
            receiverId = "uid_bob"
        )
        assertTrue(legacyAttempt.isFailure)
        assertNull(CryptoEncryptionManager.lastError.value)
    }

    @Test
    fun mutualFriendStoryFilter_includesOnlySelfAndMutualFriendsExcludesStrangersAndBlocked() {
        val now = System.currentTimeMillis()
        val myUid = "uid_me"

        val friendIds = computeMutualFriendIds(
            myUid = myUid,
            incomingFriendRequests = listOf(
                FriendRequestItem(id = "r1", senderId = "uid_friend_in", receiverId = myUid, status = "ACCEPTED"),
                FriendRequestItem(id = "r2", senderId = "uid_pending_in", receiverId = myUid, status = "PENDING"),
                FriendRequestItem(id = "r3", senderId = "uid_declined_in", receiverId = myUid, status = "DECLINED")
            ),
            sentFriendRequests = listOf(
                FriendRequestItem(id = "r4", senderId = myUid, receiverId = "uid_friend_out", status = "ACCEPTED"),
                FriendRequestItem(id = "r5", senderId = myUid, receiverId = "uid_pending_out", status = "PENDING")
            ),
            followingIds = setOf("uid_mutual_follow", "uid_one_way_following", "uid_blocked"),
            followersIds = setOf("uid_mutual_follow", "uid_one_way_follower", "uid_blocked"),
            blockedIds = setOf("uid_blocked")
        )

        assertTrue(friendIds.contains("uid_me"))
        assertTrue(friendIds.contains("uid_friend_in"))
        assertTrue(friendIds.contains("uid_friend_out"))
        assertTrue(friendIds.contains("uid_mutual_follow"))
        assertFalse(friendIds.contains("uid_pending_in"))
        assertFalse(friendIds.contains("uid_declined_in"))
        assertFalse(friendIds.contains("uid_pending_out"))
        assertFalse(friendIds.contains("uid_one_way_following"))
        assertFalse(friendIds.contains("uid_one_way_follower"))
        assertFalse(friendIds.contains("uid_blocked"))
        assertFalse(friendIds.contains("uid_stranger"))

        fun mkStory(id: String, author: String) = StoryEntity(
            id = id,
            authorId = author,
            authorName = author,
            authorAvatar = "",
            mediaUrl = "",
            caption = "story_$id",
            isBusiness = false,
            createdAt = now,
            expiresAt = now + 86_400_000L
        )

        val visible = filterStoriesForFriends(
            stories = listOf(
                mkStory("1", "uid_me"),
                mkStory("2", "uid_friend_in"),
                mkStory("3", "uid_friend_out"),
                mkStory("4", "uid_mutual_follow"),
                mkStory("5", "uid_stranger"),
                mkStory("6", "uid_one_way_following"),
                mkStory("7", "uid_pending_in"),
                mkStory("8", "uid_blocked")
            ),
            friendIds = friendIds,
            targetBusiness = false
        )

        assertEquals(setOf("1", "2", "3", "4"), visible.map { it.id }.toSet())
    }

    @Test
    fun storyMediaHelper_savesFileUriAndPreservesBitmapOnBake() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val bitmap = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        val savedUri = StoryMediaHelper.saveBitmapToLocalCache(context, bitmap)
        assertTrue(savedUri.startsWith("file://"))

        // Even when mediaUri is null and no transforms applied, baking preserves bitmap into a file:// URI
        val bakedFromBitmap = StoryMediaHelper.bakeStoryPhotoWithEdits(
            context = context,
            bitmap = bitmap,
            mediaUri = null,
            filter = StoryFilter.NONE,
            brightness = 0f,
            contrast = 1f,
            saturation = 1f,
            flipHorizontal = false,
            zoomScale = 1f
        )
        assertTrue(bakedFromBitmap.startsWith("file://"))
    }

    @Test
    fun createStoryDialog_waitsForResultAndOnlyDismissesOnSuccess() {
        var pendingCallback: ((Result<Unit>) -> Unit)? = null
        var dismissed = false

        composeTestRule.setContent {
            MaterialTheme {
                CreateStoryDialog(
                    onDismiss = { dismissed = true },
                    onPostStory = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onPostStoryWithResult = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, onResult ->
                        pendingCallback = onResult
                    }
                )
            }
        }

        composeTestRule.waitForIdle()
        // Empty story cannot be posted
        composeTestRule.onNodeWithTag("publish_story_button").performScrollTo().assertIsNotEnabled()

        // Enter caption -> publish enabled
        composeTestRule.onNodeWithTag("story_caption_input").performScrollTo().performTextInput("ستوري جديدة للأصدقاء")
        composeTestRule.waitForIdle()
        pendingCallback = null
        composeTestRule.onNodeWithTag("publish_story_button").performScrollTo().assertIsEnabled().performClick()
        composeTestRule.waitForIdle()
        org.junit.Assert.assertNotNull(pendingCallback)

        // Simulate failure -> button re-enables and dialog stays open
        pendingCallback!!.invoke(Result.failure(IllegalStateException("فشل مؤقت")))
        composeTestRule.waitForIdle()
        assertFalse(dismissed)
        composeTestRule.onNodeWithTag("publish_story_button").performScrollTo().assertIsEnabled()

        // Retry -> simulate success -> dialog dismisses
        pendingCallback = null
        composeTestRule.onNodeWithTag("publish_story_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        org.junit.Assert.assertNotNull(pendingCallback)
        pendingCallback!!.invoke(Result.success(Unit))
        composeTestRule.waitForIdle()
        assertTrue(dismissed)
    }
}
