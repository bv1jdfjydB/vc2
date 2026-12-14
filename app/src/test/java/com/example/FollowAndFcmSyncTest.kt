package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.service.FcmTokenSyncHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FollowAndFcmSyncTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("litpro_fcm_sync_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun fcmSyncHelperSkipsTokenRetrievalOnEmulator() = runBlocking {
        var providerCalls = 0
        val synced = FcmTokenSyncHelper.syncTokenIfEligible(
            context = context,
            uid = "user_emu_1",
            tokenProvider = {
                providerCalls += 1
                "token_abc"
            },
            tokenUploader = { Result.success(Unit) },
            emulatorDetector = { true }
        )

        assertFalse(synced)
        assertEquals(0, providerCalls)
    }

    @Test
    fun fcmSyncHelperCachesValidTokenAndAvoidsDuplicateRequests() = runBlocking {
        var providerCalls = 0
        var uploaderCalls = 0
        var now = 1_700_000_000_000L

        val first = FcmTokenSyncHelper.syncTokenIfEligible(
            context = context,
            uid = "user_real_1",
            tokenProvider = {
                providerCalls += 1
                "fcm_token_xyz"
            },
            tokenUploader = {
                uploaderCalls += 1
                Result.success(Unit)
            },
            nowMsProvider = { now },
            emulatorDetector = { false }
        )
        assertTrue(first)
        assertEquals(1, providerCalls)
        assertEquals(1, uploaderCalls)

        // Within 12 hours -> cached, must NOT call FirebaseMessaging token provider again
        now += TimeUnit.HOURS.toMillis(2)
        val second = FcmTokenSyncHelper.syncTokenIfEligible(
            context = context,
            uid = "user_real_1",
            tokenProvider = {
                providerCalls += 1
                "fcm_token_xyz"
            },
            tokenUploader = {
                uploaderCalls += 1
                Result.success(Unit)
            },
            nowMsProvider = { now },
            emulatorDetector = { false }
        )
        assertFalse(second)
        assertEquals(1, providerCalls)
        assertEquals(1, uploaderCalls)
    }

    @Test
    fun fcmSyncHelperAppliesSevenDayCooldownAfterTooManyRegistrations() = runBlocking {
        var providerCalls = 0
        var now = 1_700_000_000_000L

        val firstAttempt = FcmTokenSyncHelper.syncTokenIfEligible(
            context = context,
            uid = "user_quota_1",
            tokenProvider = {
                providerCalls += 1
                throw IOException("TOO_MANY_REGISTRATIONS")
            },
            tokenUploader = { Result.success(Unit) },
            nowMsProvider = { now },
            emulatorDetector = { false }
        )
        assertFalse(firstAttempt)
        assertEquals(1, providerCalls)

        // Immediate retry & 2 days later must remain blocked without calling FirebaseMessaging
        now += TimeUnit.DAYS.toMillis(2)
        val retryWithinCooldown = FcmTokenSyncHelper.syncTokenIfEligible(
            context = context,
            uid = "user_quota_1",
            tokenProvider = {
                providerCalls += 1
                "recovered_token"
            },
            tokenUploader = { Result.success(Unit) },
            nowMsProvider = { now },
            emulatorDetector = { false }
        )
        assertFalse(retryWithinCooldown)
        assertEquals(1, providerCalls)

        // After 7-day cooldown expires -> allows re-checking
        now += TimeUnit.DAYS.toMillis(6)
        val afterCooldown = FcmTokenSyncHelper.syncTokenIfEligible(
            context = context,
            uid = "user_quota_1",
            tokenProvider = {
                providerCalls += 1
                "recovered_token"
            },
            tokenUploader = { Result.success(Unit) },
            nowMsProvider = { now },
            emulatorDetector = { false }
        )
        assertTrue(afterCooldown)
        assertEquals(2, providerCalls)
    }
}
