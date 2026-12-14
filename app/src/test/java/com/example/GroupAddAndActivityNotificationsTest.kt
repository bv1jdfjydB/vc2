package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.example.data.local.entities.UserProfileEntity
import com.example.data.model.AppNotification
import com.example.data.model.GroupChat
import com.example.data.model.NotificationType
import com.example.ui.components.PostCommentsModal
import com.example.ui.screens.GroupChatScreen
import com.example.util.MentionParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GroupAddAndActivityNotificationsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val leaderUser = UserProfileEntity(
        id = "leader_1",
        name = "أمين",
        handle = "@amine",
        wilaya = "الجزائر"
    )
    private val existingMember = UserProfileEntity(
        id = "member_2",
        name = "كريم",
        handle = "@karim",
        wilaya = "وهران"
    )
    private val candidateUserA = UserProfileEntity(
        id = "cand_3",
        name = "نور الدين",
        handle = "@noureddine",
        wilaya = "قسنطينة"
    )
    private val candidateUserB = UserProfileEntity(
        id = "cand_4",
        name = "سلمى",
        handle = "@salma",
        wilaya = "تيزي وزو"
    )

    private val sampleGroup = GroupChat(
        groupId = "grp_1",
        name = "مجموعة LAIT PRO",
        description = "مجموعة تجريبية",
        leaderId = "leader_1",
        leaderName = "أمين",
        memberIds = listOf("leader_1", "member_2"),
        memberNames = mapOf("leader_1" to "أمين", "member_2" to "كريم")
    )

    @Test
    fun groupChatScreenLeaderTopBarAddMemberFiltersAndAddsUser() {
        var addedUser: UserProfileEntity? = null

        composeTestRule.setContent {
            MaterialTheme {
                GroupChatScreen(
                    group = sampleGroup,
                    messages = emptyList(),
                    currentUserId = "leader_1",
                    availableUsers = listOf(leaderUser, existingMember, candidateUserA, candidateUserB),
                    onSendMessage = { _, _ -> },
                    onDeleteMessage = {},
                    onAdmitMember = { _, _, _ -> },
                    onRejectJoinRequest = { _, _ -> },
                    onAssignMemberRole = { _, _, _ -> },
                    onRemoveOrLeaveMember = { _, _ -> },
                    onRequestJoin = {},
                    onCancelJoinRequest = {},
                    onAddMember = { user, onDone ->
                        addedUser = user
                        onDone(Result.success(Unit))
                    },
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("group_add_member_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_member_to_group_dialog").assertIsDisplayed()

        // Existing member should not appear; candidates A and B should appear
        composeTestRule.onNodeWithTag("add_member_pick_member_2").assertDoesNotExist()
        composeTestRule.onNodeWithTag("add_member_pick_cand_3").assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_member_pick_cand_4").assertIsDisplayed()

        // Filter to Salma
        composeTestRule.onNodeWithTag("add_member_search_input").performTextInput("salma")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_member_pick_cand_3").assertDoesNotExist()
        composeTestRule.onNodeWithTag("add_member_pick_cand_4").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertEquals("cand_4", addedUser?.id)
    }

    @Test
    fun groupChatScreenNonLeaderDoesNotSeeAddMemberButton() {
        composeTestRule.setContent {
            MaterialTheme {
                GroupChatScreen(
                    group = sampleGroup,
                    messages = emptyList(),
                    currentUserId = "member_2",
                    availableUsers = listOf(leaderUser, existingMember, candidateUserA),
                    onSendMessage = { _, _ -> },
                    onDeleteMessage = {},
                    onAdmitMember = { _, _, _ -> },
                    onRejectJoinRequest = { _, _ -> },
                    onAssignMemberRole = { _, _, _ -> },
                    onRemoveOrLeaveMember = { _, _ -> },
                    onRequestJoin = {},
                    onCancelJoinRequest = {},
                    onAddMember = { _, onDone -> onDone(Result.success(Unit)) },
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("group_add_member_button").assertDoesNotExist()
    }

    @Test
    fun groupManagementDialogOpensAddMemberPickerForLeader() {
        composeTestRule.setContent {
            MaterialTheme {
                GroupChatScreen(
                    group = sampleGroup,
                    messages = emptyList(),
                    currentUserId = "leader_1",
                    availableUsers = listOf(leaderUser, existingMember, candidateUserA),
                    onSendMessage = { _, _ -> },
                    onDeleteMessage = {},
                    onAdmitMember = { _, _, _ -> },
                    onRejectJoinRequest = { _, _ -> },
                    onAssignMemberRole = { _, _, _ -> },
                    onRemoveOrLeaveMember = { _, _ -> },
                    onRequestJoin = {},
                    onCancelJoinRequest = {},
                    onAddMember = { _, onDone -> onDone(Result.success(Unit)) },
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("group_manage_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("group_management_add_member_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_member_to_group_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_member_pick_cand_3").assertIsDisplayed()
    }

    @Test
    fun mentionParserExtractsMentionsExcludesSelfAndAppliesSelection() {
        val users = listOf(leaderUser, candidateUserA, candidateUserB)
        val mentioned = MentionParser.extractMentionedUsers(
            text = "مرحبا @noureddine و @salma و @amine و @noureddine",
            users = users,
            excludeUserIds = setOf("leader_1")
        )
        assertEquals(listOf("cand_3", "cand_4"), mentioned.map { it.id })

        val completed = MentionParser.applyMentionSelection("أهلا @nour", candidateUserA)
        assertEquals("أهلا @noureddine ", completed)
    }

    @Test
    fun notificationTypeFromRemoteTypeMapsAllActivityTypes() {
        assertEquals(NotificationType.POST_LIKE, NotificationType.fromRemoteType("POST_LIKE"))
        assertEquals(NotificationType.VOICE_COMMENT, NotificationType.fromRemoteType("POST_COMMENT"))
        assertEquals(NotificationType.VOICE_COMMENT, NotificationType.fromRemoteType("COMMENT_REPLY"))
        assertEquals(NotificationType.MENTION, NotificationType.fromRemoteType("MENTION"))
        assertEquals(NotificationType.PROFILE_VISIT, NotificationType.fromRemoteType("PROFILE_VISIT"))
        assertEquals(NotificationType.GROUP_ADDED, NotificationType.fromRemoteType("GROUP_ADDED"))
    }

    @Test
    fun notificationsModalDisplaysAllActivityTypesAndTriggersClick() {
        val clickedIds = mutableListOf<String>()
        val list = listOf(
            AppNotification(
                id = "act_like_1",
                title = "سلمى",
                message = "أعجبت بمنشورك",
                timeAgo = "الآن",
                type = NotificationType.POST_LIKE,
                relatedPostId = "post_1",
                relatedUserId = "cand_4"
            ),
            AppNotification(
                id = "act_comment_1",
                title = "كريم",
                message = "علّق على منشورك",
                timeAgo = "منذ دقيقة",
                type = NotificationType.VOICE_COMMENT,
                relatedPostId = "post_1",
                relatedUserId = "member_2"
            ),
            AppNotification(
                id = "act_mention_1",
                title = "نور الدين",
                message = "أشار إليك (@) في منشور",
                timeAgo = "منذ 2 دقيقة",
                type = NotificationType.MENTION,
                relatedPostId = "post_2",
                relatedUserId = "cand_3"
            ),
            AppNotification(
                id = "act_visit_1",
                title = "سلمى",
                message = "زارت ملفك الشخصي",
                timeAgo = "منذ 5 دقائق",
                type = NotificationType.PROFILE_VISIT,
                relatedUserId = "cand_4"
            ),
            AppNotification(
                id = "act_group_1",
                title = "أمين",
                message = "أضافك إلى مجموعة LAIT PRO",
                timeAgo = "منذ 10 دقائق",
                type = NotificationType.GROUP_ADDED,
                relatedUserId = "leader_1",
                relatedGroupId = "grp_1"
            )
        )

        composeTestRule.setContent {
            MaterialTheme {
                NotificationsModal(
                    notifications = list,
                    allUsers = listOf(leaderUser, existingMember, candidateUserA, candidateUserB),
                    onNotificationClick = { clickedIds.add(it.id) },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        list.forEach { notif ->
            composeTestRule.onNodeWithTag("notifications_list")
                .performScrollToNode(hasTestTag("notification_row_${notif.id}"))
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("notification_type_badge_${notif.id}", useUnmergedTree = true)
                .assertIsDisplayed()
            composeTestRule.onNodeWithTag("notification_row_${notif.id}")
                .assertIsDisplayed()
                .performClick()
        }
        composeTestRule.waitForIdle()
        assertEquals(list.map { it.id }, clickedIds)
    }

    @Test
    fun postCommentsModalShowsMentionSuggestionsAndInsertsHandle() {
        var submittedComment = ""

        composeTestRule.setContent {
            MaterialTheme {
                PostCommentsModal(
                    postId = "post_1",
                    comments = emptyList(),
                    allUsers = listOf(leaderUser, candidateUserA, candidateUserB),
                    currentUserId = "leader_1",
                    onAddComment = { submittedComment = it },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("comment_input_field").performTextInput("شاهد هذا @sal")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("comment_mention_suggestions").assertIsDisplayed()
        composeTestRule.onNodeWithTag("comment_mention_chip_cand_4").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("شاهد هذا @salma ").assertIsDisplayed()
        composeTestRule.onNodeWithTag("send_comment_button").performClick()
        composeTestRule.waitForIdle()

        assertTrue(submittedComment.contains("@salma"))
    }
}
