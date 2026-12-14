package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.entities.EphemeralMessageEntity
import com.example.data.local.entities.SavedPostEntity
import com.example.data.local.entities.UserProfileEntity
import com.example.data.repository.AppRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.AuthState
import com.example.data.repository.RegistrationDraft
import com.example.ui.screens.AuthScreen
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AccountPersistenceTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private val testDbName = "test_accounts_persistence_db"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(testDbName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(testDbName)
    }

    @Test
    fun allSavedAccountsPersistAcrossDatabaseCloseAndReopen() = runBlocking {
        val account1 = UserProfileEntity(
            id = "uid_personal_1",
            name = "أمين بن علي",
            handle = "@amine_dz",
            accountType = "STANDARD",
            verificationStatus = "UNVERIFIED",
            wilaya = "الجزائر (16)",
            bio = "حساب شخصي محفوظ",
            phone = "+213550112233",
            email = "amine@example.com",
            isProfileCompleted = true
        )
        val account2 = UserProfileEntity(
            id = "uid_business_2",
            name = "مؤسسة الأوراس للتجارة",
            handle = "@aures_b2b",
            accountType = "BUSINESS",
            verificationStatus = "VERIFIED_BUSINESS",
            wilaya = "باتنة (05)",
            companyName = "Aures Wholesale SARL",
            bio = "تجارة الجملة والمواد الغذائية",
            phone = "+213661445566",
            email = "contact@aures.dz",
            isProfileCompleted = true,
            wholesaleStatus = "ACTIVATED",
            wholesaleStoreName = "متجر الأوراس"
        )

        val dbSession1 = Room.databaseBuilder(context, AppDatabase::class.java, testDbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        dbSession1.userDao().insertUsers(listOf(account1, account2))
        dbSession1.close()

        // Simulate app exit and cold restart by opening a fresh Room database instance
        val dbSession2 = Room.databaseBuilder(context, AppDatabase::class.java, testDbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        val loadedAccounts = dbSession2.userDao().getAllUsersOnce()
        val loadedById = dbSession2.userDao().getUserByIdOnce("uid_business_2")
        val loadedByEmail = dbSession2.userDao().getUserByEmailOnce("amine@example.com")
        dbSession2.close()

        assertEquals(2, loadedAccounts.size)
        assertNotNull(loadedById)
        assertEquals("ACTIVATED", loadedById?.wholesaleStatus)
        assertTrue(loadedById?.isProfileCompleted == true)
        assertNotNull(loadedByEmail)
        assertEquals("أمين بن علي", loadedByEmail?.name)
        assertTrue(loadedByEmail?.isProfileCompleted == true)
    }

    @Test
    fun savedPostsPersistAcrossDatabaseCloseAndReopen() = runBlocking {
        val dbSession1 = Room.databaseBuilder(context, AppDatabase::class.java, testDbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        dbSession1.savedPostDao().savePost(
            SavedPostEntity(
                postId = "post_saved_101",
                userId = "uid_personal_1",
                savedAt = 1_700_000_000_000L
            )
        )
        dbSession1.close()

        val dbSession2 = Room.databaseBuilder(context, AppDatabase::class.java, testDbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        val idsAfterReopen = dbSession2.savedPostDao().getSavedPostIdsOnce("uid_personal_1")
        assertEquals(listOf("post_saved_101"), idsAfterReopen)

        dbSession2.savedPostDao().removeSavedPost("uid_personal_1", "post_saved_101")
        val idsAfterDelete = dbSession2.savedPostDao().getSavedPostIdsOnce("uid_personal_1")
        dbSession2.close()
        assertTrue(idsAfterDelete.isEmpty())
    }

    @Test
    fun savedMessagesSurvivePurgeExpiredAndDatabaseReopen() = runBlocking {
        val oldTimestamp = 1_000_000L
        val nowTimestamp = oldTimestamp + 172_800_000L // +48 hours (past 24h TTL)

        val savedMsg = EphemeralMessageEntity(
            id = "msg_saved_keep",
            senderId = "uid_personal_1",
            senderName = "أمين",
            receiverId = "uid_peer_2",
            content = "رسالة مهمة محفوظة",
            mediaType = "TEXT",
            createdAt = oldTimestamp,
            expiresAt = oldTimestamp + 86_400_000L,
            isRead = true,
            isSaved = true
        )
        val expiredMsg = EphemeralMessageEntity(
            id = "msg_unsaved_expire",
            senderId = "uid_personal_1",
            senderName = "أمين",
            receiverId = "uid_peer_2",
            content = "رسالة مؤقتة تنتهي",
            mediaType = "TEXT",
            createdAt = oldTimestamp,
            expiresAt = oldTimestamp + 86_400_000L,
            isRead = true,
            isSaved = false
        )

        val db1 = Room.databaseBuilder(context, AppDatabase::class.java, testDbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        db1.messageDao().insertMessages(listOf(savedMsg, expiredMsg))
        val expiredCount = db1.messageDao().countExpiredMessages(nowTimestamp)
        assertEquals(1, expiredCount)
        val purged = db1.messageDao().purgeExpiredMessages(nowTimestamp)
        assertEquals(1, purged)
        db1.close()

        val db2 = Room.databaseBuilder(context, AppDatabase::class.java, testDbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        val remaining = db2.messageDao().getAllActiveMessages()
        val persistedIds = remaining.firstOrNull()?.map { it.id }.orEmpty()
        db2.close()
        assertEquals(listOf("msg_saved_keep"), persistedIds)
    }

    @Test
    fun messageReactionsPersistAcrossDatabaseReopen() = runBlocking {
        val now = System.currentTimeMillis()
        val msg = EphemeralMessageEntity(
            id = "msg_react_1",
            senderId = "uid_1",
            senderName = "أمين",
            receiverId = "uid_2",
            content = "رسالة للتفاعل",
            mediaType = "TEXT",
            createdAt = now,
            expiresAt = now + 86_400_000L
        )

        val db1 = Room.databaseBuilder(context, AppDatabase::class.java, testDbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        db1.messageDao().insertMessage(msg)
        val serialized = EphemeralMessageEntity.serializeReactionsJson(mapOf("uid_2" to "❤️", "uid_1" to "😂"))
        db1.messageDao().updateReactionsJson("msg_react_1", serialized)
        db1.close()

        val db2 = Room.databaseBuilder(context, AppDatabase::class.java, testDbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        val reloaded = db2.messageDao().getMessageById("msg_react_1")
        db2.close()

        assertNotNull(reloaded)
        assertEquals(mapOf("uid_2" to "❤️", "uid_1" to "😂"), reloaded?.parsedReactions())
    }

    @Test
    fun mergeAccountsPreservesCompletedProfileAndPiiDuringSync() {
        val localSaved = UserProfileEntity(
            id = "uid_123",
            name = "كريم زروقي",
            handle = "@karim_z",
            accountType = "BUSINESS",
            wilaya = "وهران (31)",
            bio = "مهندس ومستثمر",
            phone = "+213770123456",
            email = "karim@example.com",
            isProfileCompleted = true,
            wholesaleStatus = "PENDING_REVIEW",
            wholesaleRequestedAt = 1000L,
            wholesaleActivationAt = 172801000L
        )

        // Case 1: Remote public profile sync arrives without PII or isProfileCompleted=false
        val remotePublicOnly = UserProfileEntity(
            id = "uid_123",
            name = "كريم زروقي",
            handle = "@karim_z",
            accountType = "BUSINESS",
            wilaya = "وهران (31)",
            bio = "مهندس ومستثمر",
            phone = "",
            email = "",
            isProfileCompleted = false,
            wholesaleStatus = "NONE"
        )
        val mergedPublic = AppRepository.mergeAccountsPreservingData(
            local = localSaved,
            remote = remotePublicOnly,
            isRemotePublicOnly = true
        )
        assertTrue(mergedPublic.isProfileCompleted)
        assertEquals("karim@example.com", mergedPublic.email)
        assertEquals("+213770123456", mergedPublic.phone)
        assertEquals("PENDING_REVIEW", mergedPublic.wholesaleStatus)

        // Case 2: Remote owner sync returns incomplete profile while local is already completed
        val staleRemoteOwner = UserProfileEntity(
            id = "uid_123",
            name = "",
            handle = "@karim_z",
            isProfileCompleted = false,
            wholesaleStatus = "NONE"
        )
        val mergedOwner = AppRepository.mergeAccountsPreservingData(
            local = localSaved,
            remote = staleRemoteOwner,
            isRemotePublicOnly = false
        )
        assertTrue(mergedOwner.isProfileCompleted)
        assertEquals("كريم زروقي", mergedOwner.name)
        assertEquals("مهندس ومستثمر", mergedOwner.bio)
        assertEquals("PENDING_REVIEW", mergedOwner.wholesaleStatus)
    }

    @Test
    fun registrationDraftPersistsAcrossAuthRepositoryInstances() {
        val authRepo1 = AuthRepository(context)
        val draft = RegistrationDraft(
            fullName = "ياسين بوعلام",
            handle = "@yacine_dz",
            phone = "+213555998877",
            wilaya = "سطيف (19)"
        )
        authRepo1.saveRegistrationDraft(draft)
        authRepo1.cleanup()

        val authRepo2 = AuthRepository(context)
        val restored = authRepo2.getSavedRegistrationDraft()
        assertNotNull(restored)
        assertEquals("ياسين بوعلام", restored?.fullName)
        assertEquals("@yacine_dz", restored?.handle)
        assertEquals("+213555998877", restored?.phone)
        assertEquals("سطيف (19)", restored?.wilaya)

        authRepo2.clearRegistrationDraft()
        assertNull(authRepo2.getSavedRegistrationDraft())
        authRepo2.cleanup()
    }

    @Test
    fun authScreenDisplaysSavedDatabaseAccountsAndAllowsQuickSignIn() {
        var signInClicked = false
        val savedAccounts = listOf(
            UserProfileEntity(
                id = "uid_saved_1",
                name = "سارة منصوري",
                handle = "@sara_biz",
                email = "sara@izem.dz",
                accountType = "BUSINESS",
                isProfileCompleted = true
            )
        )

        composeTestRule.setContent {
            MaterialTheme {
                AuthScreen(
                    authState = AuthState.Unauthenticated,
                    savedAccounts = savedAccounts,
                    onGoogleSignIn = { signInClicked = true },
                    onToggleTheme = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("saved_accounts_section").assertIsDisplayed()
        composeTestRule.onNodeWithText("سارة منصوري").assertIsDisplayed()
        composeTestRule.onNodeWithTag("saved_account_card_uid_saved_1").performClick()
        composeTestRule.waitForIdle()
        assertTrue(signInClicked)
    }
}
