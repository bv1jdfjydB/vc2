package com.example.service

import android.content.Context
import android.os.Build
import android.util.Log
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

/**
 * Coordinates FCM token retrieval and Firestore persistence with caching, deduplication,
 * emulator protection, and long backoff on hard failures such as TOO_MANY_REGISTRATIONS.
 */
object FcmTokenSyncHelper {

    private const val TAG = "FcmTokenSyncHelper"
    private const val PREFS_NAME = "litpro_fcm_sync_prefs"
    private const val KEY_SYNCED_UID = "synced_uid"
    private const val KEY_SYNCED_TOKEN = "synced_token"
    private const val KEY_SYNCED_AT_MS = "synced_at_ms"
    private const val KEY_BLOCKED_UNTIL_MS = "blocked_until_ms"

    private val REFRESH_INTERVAL_MS = TimeUnit.HOURS.toMillis(12)
    private val HARD_FAILURE_BACKOFF_MS = TimeUnit.DAYS.toMillis(7)
    private val TRANSIENT_FAILURE_BACKOFF_MS = TimeUnit.HOURS.toMillis(1)

    private val syncMutex = Mutex()

    @Volatile
    private var inFlightUid: String? = null

    fun isLikelyEmulator(): Boolean {
        val fingerprint = Build.FINGERPRINT.orEmpty()
        val model = Build.MODEL.orEmpty()
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val brand = Build.BRAND.orEmpty()
        val device = Build.DEVICE.orEmpty()
        val product = Build.PRODUCT.orEmpty()
        val hardware = Build.HARDWARE.orEmpty()

        return fingerprint.startsWith("generic", ignoreCase = true) ||
            fingerprint.startsWith("unknown", ignoreCase = true) ||
            fingerprint.contains("emulator", ignoreCase = true) ||
            fingerprint.contains("test-keys", ignoreCase = true) && hardware.contains("ranchu", ignoreCase = true) ||
            model.contains("google_sdk", ignoreCase = true) ||
            model.contains("Emulator", ignoreCase = true) ||
            model.contains("Android SDK built for", ignoreCase = true) ||
            manufacturer.contains("Genymotion", ignoreCase = true) ||
            hardware.contains("goldfish", ignoreCase = true) ||
            hardware.contains("ranchu", ignoreCase = true) ||
            product.contains("sdk_gphone", ignoreCase = true) ||
            product.contains("google_sdk", ignoreCase = true) ||
            product.contains("emulator", ignoreCase = true) ||
            product.contains("simulator", ignoreCase = true) ||
            (brand.startsWith("generic", ignoreCase = true) && device.startsWith("generic", ignoreCase = true))
    }

    fun isTokenRequestBlocked(
        context: Context,
        uid: String,
        nowMs: Long = System.currentTimeMillis(),
        emulatorDetector: () -> Boolean = ::isLikelyEmulator
    ): Boolean {
        if (uid.isBlank() || emulatorDetector()) return true
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val blockedUntil = prefs.getLong(KEY_BLOCKED_UNTIL_MS, 0L)
        if (nowMs < blockedUntil) return true

        val lastUid = prefs.getString(KEY_SYNCED_UID, "").orEmpty()
        val lastToken = prefs.getString(KEY_SYNCED_TOKEN, "").orEmpty()
        val lastSyncedAt = prefs.getLong(KEY_SYNCED_AT_MS, 0L)
        return lastUid == uid &&
            lastToken.isNotBlank() &&
            lastSyncedAt > 0L &&
            (nowMs - lastSyncedAt) < REFRESH_INTERVAL_MS
    }

    fun recordSyncedToken(
        context: Context,
        uid: String,
        token: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (uid.isBlank() || token.isBlank()) return
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SYNCED_UID, uid)
            .putString(KEY_SYNCED_TOKEN, token)
            .putLong(KEY_SYNCED_AT_MS, nowMs)
            .remove(KEY_BLOCKED_UNTIL_MS)
            .apply()
    }

    fun recordTokenFailure(
        context: Context,
        error: Throwable,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val message = generateSequence(error) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" | ")
        val isHardQuotaError = message.contains("TOO_MANY_REGISTRATIONS", ignoreCase = true) ||
            message.contains("INVALID_SENDER", ignoreCase = true) ||
            message.contains("PHONE_REGISTRATION_ERROR", ignoreCase = true)
        val cooldown = if (isHardQuotaError) HARD_FAILURE_BACKOFF_MS else TRANSIENT_FAILURE_BACKOFF_MS
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_BLOCKED_UNTIL_MS, nowMs + cooldown)
            .apply()
        if (isHardQuotaError) {
            disableAutoInitSafely()
        }
    }

    fun disableAutoInitSafely() {
        try {
            FirebaseMessaging.getInstance().isAutoInitEnabled = false
        } catch (_: Exception) {
            // Ignored when FirebaseMessaging is unavailable (e.g. unit tests)
        }
    }

    suspend fun syncTokenIfEligible(
        context: Context,
        uid: String,
        tokenProvider: suspend () -> String? = {
            val messaging = FirebaseMessaging.getInstance()
            if (!messaging.isAutoInitEnabled) {
                messaging.isAutoInitEnabled = true
            }
            messaging.token.await()
        },
        tokenUploader: suspend (String) -> Result<Unit> = { token ->
            FirestoreService.getInstance(context.applicationContext).updateFcmToken(token)
        },
        nowMsProvider: () -> Long = { System.currentTimeMillis() },
        emulatorDetector: () -> Boolean = ::isLikelyEmulator
    ): Boolean {
        if (uid.isBlank()) return false
        val appContext = context.applicationContext
        val nowMs = nowMsProvider()
        if (isTokenRequestBlocked(appContext, uid, nowMs, emulatorDetector)) {
            if (emulatorDetector()) {
                disableAutoInitSafely()
            }
            return false
        }

        return syncMutex.withLock {
            val lockedNowMs = nowMsProvider()
            if (isTokenRequestBlocked(appContext, uid, lockedNowMs, emulatorDetector) || inFlightUid == uid) {
                return@withLock false
            }
            inFlightUid = uid
            try {
                val token = tokenProvider()?.trim().orEmpty()
                if (token.isBlank()) return@withLock false
                val result = tokenUploader(token)
                if (result.isSuccess) {
                    recordSyncedToken(appContext, uid, token, lockedNowMs)
                    true
                } else {
                    false
                }
            } catch (e: Exception) {
                recordTokenFailure(appContext, e, nowMsProvider())
                Log.w(TAG, "FCM token sync deferred after failure: ${e.message}")
                false
            } finally {
                if (inFlightUid == uid) {
                    inFlightUid = null
                }
            }
        }
    }
}
