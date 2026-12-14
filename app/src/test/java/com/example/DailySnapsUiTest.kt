package com.example

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.DailySnap
import com.example.ui.components.partitionDailySnapsForTray
import com.example.ui.localization.LocalizationManager
import com.example.ui.localization.LocalizationProvider
import com.example.ui.screens.MessagesScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DailySnapsUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun partitionDailySnapsGroupsByAuthorFiltersExpiredAndPrioritizesUnseen() {
        val now = System.currentTimeMillis()
        val snaps = listOf(
            DailySnap(
                snapId = "my_1",
                authorId = "me",
                authorName = "أنا",
                mediaUrl = "data:image/webp;base64,AAA",
                createdAt = now - 2_000L,
                expiresAt = now + 86_000_000L
            ),
            DailySnap(
                snapId = "u1_a",
                authorId = "u1",
                authorName = "أحمد",
                mediaUrl = "data:image/webp;base64,BBB",
                viewedByIds = listOf("me"),
                reactions = mapOf("me" to "❤️"),
                createdAt = now - 10_000L,
                expiresAt = now + 86_000_000L
            ),
            DailySnap(
                snapId = "u2_a",
                authorId = "u2",
                authorName = "سارة",
                mediaUrl = "data:image/webp;base64,CCC",
                viewedByIds = emptyList(),
                createdAt = now - 20_000L,
                expiresAt = now + 86_000_000L
            ),
            DailySnap(
                snapId = "u2_b",
                authorId = "u2",
                authorName = "سارة",
                mediaUrl = "data:image/webp;base64,DDD",
                viewedByIds = emptyList(),
                createdAt = now - 5_000L,
                expiresAt = now + 86_000_000L
            ),
            DailySnap(
                snapId = "expired_1",
                authorId = "u3",
                authorName = "منتهي",
                mediaUrl = "data:image/webp;base64,EEE",
                createdAt = now - 90_000_000L,
                expiresAt = now - 1_000L
            )
        )

        // Default mode removes already-seen snaps/authors immediately for the viewer
        val (mySnaps, unseenGroups) = partitionDailySnapsForTray(snaps, currentUserId = "me", nowMs = now)
        assertEquals(1, mySnaps.size)
        assertEquals("my_1", mySnaps.first().snapId)
        assertEquals(1, unseenGroups.size)
        assertEquals("u2", unseenGroups[0].authorId)
        assertEquals(2, unseenGroups[0].unseenSnaps.size)
        assertTrue(unseenGroups[0].hasUnseen)

        // With includeViewed = true, unseen author u2 is prioritized before already-seen author u1
        val (_, allGroups) = partitionDailySnapsForTray(
            snaps,
            currentUserId = "me",
            nowMs = now,
            includeViewed = true
        )
        assertEquals(2, allGroups.size)
        assertEquals("u2", allGroups[0].authorId)
        assertEquals("u1", allGroups[1].authorId)
        assertEquals(0, allGroups[1].unseenSnaps.size)
        assertEquals("❤️", allGroups[1].myLatestReaction)
    }

    @Test
    fun dailySnapSquareTrayAllowsViewingOnceAndRemovesSnapImmediatelyAfterViewing() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val localizationManager = LocalizationManager.getInstance(context)
        localizationManager.setLanguage(context, "ar")

        val now = System.currentTimeMillis()
        val viewedLog = mutableListOf<String>()
        var reactedPair: Pair<String, String>? = null

        composeTestRule.setContent {
            val snaps = remember {
                mutableStateListOf(
                    DailySnap(
                        snapId = "snap_sara_1",
                        authorId = "u_sara",
                        authorName = "سارة بن علي",
                        mediaUrl = "data:image/webp;base64,AAAA",
                        caption = "لقطة صباحية",
                        viewedByIds = emptyList(),
                        reactions = emptyMap(),
                        createdAt = now - 5_000L,
                        expiresAt = now + 86_400_000L
                    )
                )
            }

            LocalizationProvider(localizationManager = localizationManager) {
                MaterialTheme {
                    MessagesScreen(
                        peers = emptyList(),
                        onSelectPeer = {},
                        allMessages = emptyList(),
                        currentUserId = "viewer_me",
                        dailySnaps = snaps.toList(),
                        onMarkDailySnapViewed = { snapId ->
                            viewedLog.add(snapId)
                            val idx = snaps.indexOfFirst { it.snapId == snapId }
                            if (idx >= 0) {
                                val old = snaps[idx]
                                if (!old.viewedByIds.contains("viewer_me")) {
                                    snaps[idx] = old.copy(viewedByIds = old.viewedByIds + "viewer_me")
                                }
                            }
                        },
                        onReactDailySnap = { snapId, emoji ->
                            reactedPair = snapId to emoji
                            val idx = snaps.indexOfFirst { it.snapId == snapId }
                            if (idx >= 0) {
                                val old = snaps[idx]
                                snaps[idx] = old.copy(reactions = old.reactions + ("viewer_me" to emoji))
                            }
                        }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_snaps_tray").assertIsDisplayed()
        composeTestRule.onNodeWithTag("send_daily_snap_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("daily_snaps_board_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("daily_snap_person_u_sara").assertIsDisplayed()
        composeTestRule.onNodeWithTag("daily_snap_corner_avatar_u_sara", useUnmergedTree = true).assertIsDisplayed()

        // Tap Sara's square snap card -> opens full-screen view-once viewer
        composeTestRule.onNodeWithTag("daily_snap_person_u_sara").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("view_once_snap_modal").assertIsDisplayed()
        composeTestRule.onNodeWithTag("snap_emoji_bar").assertIsDisplayed()

        // Tap 🔥 emoji reaction
        composeTestRule.onNodeWithTag("snap_react_emoji_🔥").performClick()
        composeTestRule.waitForIdle()
        assertEquals("snap_sara_1" to "🔥", reactedPair)

        // Close viewer -> snap is marked viewed AND immediately removed from the viewer's tray
        composeTestRule.onNodeWithTag("close_snap_viewer_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(viewedLog.contains("snap_sara_1"))
        composeTestRule.onAllNodesWithTag("view_once_snap_modal").assertCountEquals(0)
        composeTestRule.onAllNodesWithTag("daily_snap_person_u_sara").assertCountEquals(0)

        // Direct empty-state remains cleanly accessible below the tray
        composeTestRule.onNodeWithTag("messages_empty_state").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun snapsBoardCardPlaysMultipleUsersSequentiallyAndRemovesAllAfterViewing() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val localizationManager = LocalizationManager.getInstance(context)
        localizationManager.setLanguage(context, "ar")

        val now = System.currentTimeMillis()
        val viewedLog = mutableListOf<String>()

        composeTestRule.setContent {
            val snaps = remember {
                mutableStateListOf(
                    DailySnap(
                        snapId = "snap_sara_board",
                        authorId = "u_sara",
                        authorName = "سارة",
                        mediaUrl = "data:image/webp;base64,AAAA",
                        createdAt = now - 20_000L,
                        expiresAt = now + 86_400_000L
                    ),
                    DailySnap(
                        snapId = "snap_karim_board",
                        authorId = "u_karim",
                        authorName = "كريم",
                        mediaUrl = "data:image/webp;base64,BBBB",
                        createdAt = now - 5_000L,
                        expiresAt = now + 86_400_000L
                    )
                )
            }

            LocalizationProvider(localizationManager = localizationManager) {
                MaterialTheme {
                    MessagesScreen(
                        peers = emptyList(),
                        onSelectPeer = {},
                        allMessages = emptyList(),
                        currentUserId = "viewer_me",
                        dailySnaps = snaps.toList(),
                        onMarkDailySnapViewed = { snapId ->
                            viewedLog.add(snapId)
                            val idx = snaps.indexOfFirst { it.snapId == snapId }
                            if (idx >= 0) {
                                val old = snaps[idx]
                                if (!old.viewedByIds.contains("viewer_me")) {
                                    snaps[idx] = old.copy(viewedByIds = old.viewedByIds + "viewer_me")
                                }
                            }
                        }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_snaps_board_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("daily_snaps_board_card").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("view_once_snap_modal").assertIsDisplayed()
        composeTestRule.onNodeWithTag("snap_next_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Second snap reached; tapping next/close finishes board and removes both snaps
        composeTestRule.onNodeWithTag("snap_next_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithTag("view_once_snap_modal").assertCountEquals(0)
        assertTrue(viewedLog.contains("snap_sara_board"))
        assertTrue(viewedLog.contains("snap_karim_board"))
        composeTestRule.onAllNodesWithTag("daily_snap_person_u_sara").assertCountEquals(0)
        composeTestRule.onAllNodesWithTag("daily_snap_person_u_karim").assertCountEquals(0)
    }

    @Test
    fun tappingSendDailySnapCardOpensCreateDialog() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val localizationManager = LocalizationManager.getInstance(context)
        localizationManager.setLanguage(context, "ar")

        composeTestRule.setContent {
            LocalizationProvider(localizationManager = localizationManager) {
                MaterialTheme {
                    MessagesScreen(
                        peers = emptyList(),
                        onSelectPeer = {},
                        allMessages = emptyList(),
                        currentUserId = "viewer_me",
                        dailySnaps = emptyList()
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("send_daily_snap_card").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("create_daily_snap_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("snap_pick_gallery_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("snap_capture_camera_button").assertIsDisplayed()
    }

    @Test
    fun viewOnceSnapModalDisplaysSegmentedProgressAnd24hTtlAndTransitionsSmoothly() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val localizationManager = LocalizationManager.getInstance(context)
        localizationManager.setLanguage(context, "ar")
        val now = System.currentTimeMillis()
        val snaps = listOf(
            DailySnap(
                snapId = "snap_prog_1",
                authorId = "u_prog",
                authorName = "ياسين",
                mediaUrl = "data:image/webp;base64,AAAA",
                createdAt = now - 60_000L,
                expiresAt = now + 10 * 3600_000L
            ),
            DailySnap(
                snapId = "snap_prog_2",
                authorId = "u_prog",
                authorName = "ياسين",
                mediaUrl = "data:image/webp;base64,BBBB",
                createdAt = now - 30_000L,
                expiresAt = now + 12 * 3600_000L
            )
        )

        composeTestRule.setContent {
            LocalizationProvider(localizationManager = localizationManager) {
                MaterialTheme {
                    com.example.ui.components.ViewOnceDailySnapModal(
                        snaps = snaps,
                        currentUserId = "viewer_me",
                        isOwnerPreview = false,
                        onMarkSnapViewed = {},
                        onReactSnap = { _, _ -> },
                        onDeleteMySnap = {},
                        onDismiss = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("snap_viewer_segments_row").assertIsDisplayed()
        composeTestRule.onNodeWithTag("snap_progress_segment_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("snap_progress_segment_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("snap_ephemeral_ttl_badge").assertIsDisplayed()

        composeTestRule.onNodeWithTag("snap_next_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("view_once_snap_modal").assertIsDisplayed()
        composeTestRule.onNodeWithTag("snap_progress_segment_1").assertIsDisplayed()
    }
}
