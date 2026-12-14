package com.example

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.entities.SocialPostEntity
import com.example.service.CallNotificationHelper
import com.example.util.PostMediaHelper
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
class MainActivityStartupAndBrandingTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private lateinit var context: Context
    private val legacyDbName = "legacy_v1_upgrade_test.db"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(legacyDbName)
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(legacyDbName)
        CallNotificationHelper.clearNotifiedHistoryForTests(context)
    }

    @Test
    fun mainActivityColdLaunchRendersLitproBrandingAndAuthLogo() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_litpro_logo").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_litpro_title").assertIsDisplayed()
        composeRule.onNodeWithText("تسجيل الدخول إلى LAIT PRO").assertIsDisplayed()
    }

    @Test
    fun appResourcesUseLitproBranding() {
        assertEquals("LAIT PRO", context.getString(R.string.app_name))
        val supportEmail = context.getString(R.string.temp_email)
        assertTrue(supportEmail.contains("support@litpro.dz"))
        assertFalse(supportEmail.contains("bizconnect", ignoreCase = true))
    }

    @Test
    fun notificationsUseLitproSilhouetteAndLargeIcon() {
        CallNotificationHelper.showMessageNotification(
            context = context,
            messageId = "brand_notif_1",
            senderId = "user_99",
            senderName = "أحمد",
            preview = "مرحباً من litpro"
        )
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val posted = Shadows.shadowOf(nm).allNotifications.lastOrNull()
        assertNotNull(posted)
        assertEquals(R.drawable.ic_litpro_notification, posted!!.smallIcon.resId)
        assertNotNull(posted.getLargeIcon())

        val bgNotif = CallNotificationHelper.buildBackgroundSyncNotification(context)
        assertEquals(R.drawable.ic_litpro_notification, bgNotif.smallIcon.resId)
    }

    @Test
    fun legacyVersion1DatabaseMigratesToVersion15WithoutDataLoss() = runBlocking {
        val dbFile = context.getDatabasePath(legacyDbName)
        dbFile.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { legacyDb ->
            legacyDb.execSQL(
                """
                CREATE TABLE `users` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `name` TEXT NOT NULL,
                    `handle` TEXT NOT NULL
                )
                """.trimIndent()
            )
            legacyDb.execSQL("INSERT INTO `users` (`id`, `name`, `handle`) VALUES ('u_legacy_1', 'خالد', '@khaled')")
            legacyDb.version = 1
        }

        val upgradedDb = Room.databaseBuilder(context, AppDatabase::class.java, legacyDbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        val preserved = upgradedDb.userDao().getUserByIdOnce("u_legacy_1")
        val voicePost = SocialPostEntity(
            id = "vp_migrated_1",
            authorId = "u_legacy_1",
            authorName = "خالد",
            authorHandle = "@khaled",
            authorType = "STANDARD",
            authorVerification = "UNVERIFIED",
            content = "منشور صوتي بعد الترقية",
            postType = "VOICE_POST",
            isVoicePost = true,
            voiceDurationSeconds = 18,
            audioUrl = "https://firebasestorage.example.com/voice.m4a"
        )
        upgradedDb.socialFeedDao().insertPost(voicePost)
        val reloadedPost = upgradedDb.socialFeedDao().getPostById("vp_migrated_1")
        upgradedDb.close()

        assertNotNull(preserved)
        assertEquals("خالد", preserved?.name)
        assertEquals("@khaled", preserved?.handle)
        assertEquals("https://firebasestorage.example.com/voice.m4a", reloadedPost?.audioUrl)
    }

    @Test
    fun postMediaHelperDistinguishesChunkedImagesAndAudioFromVideos() {
        assertTrue(PostMediaHelper.isImagePathString("fbmedia://pi_abc123"))
        assertFalse(PostMediaHelper.isVideoPathString("fbmedia://pi_abc123"))
        assertTrue(PostMediaHelper.isAudioPathString("fbmedia://vp_voice123"))
        assertFalse(PostMediaHelper.isVideoPathString("fbmedia://vp_voice123"))
        assertTrue(PostMediaHelper.isAudioPathString("fbmedia://vm_chat123"))
        assertFalse(PostMediaHelper.isVideoPathString("fbmedia://vm_chat123"))
        assertTrue(PostMediaHelper.isVideoPathString("fbmedia://pv_video123"))
        assertTrue(PostMediaHelper.isVideoPathString("fbmedia://st_storyvid123"))
    }
}
