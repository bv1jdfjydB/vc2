package com.example.service

import android.util.Log
import com.example.worker.BackgroundNotificationScheduler
import com.example.worker.BackgroundNotificationWorker
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Handles FCM tokens and high-priority data/notification pushes, delegating background sync,
 * Room caching, and deduplicated notification dispatch to WorkManager ([BackgroundNotificationWorker]).
 */
class IzexsFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        CallNotificationHelper.ensureChannels(applicationContext)
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (token.isBlank()) return
        serviceScope.launch {
            try {
                val res = FirestoreService.getInstance(applicationContext).updateFcmToken(token)
                val uid = try {
                    com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
                } catch (_: Exception) {
                    ""
                }
                if (res.isSuccess && uid.isNotBlank()) {
                    FcmTokenSyncHelper.recordSyncedToken(applicationContext, uid, token)
                }
                BackgroundNotificationScheduler.triggerImmediateSync(applicationContext)
            } catch (e: Exception) {
                Log.w(TAG, "Failed syncing refreshed FCM token", e)
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        CallNotificationHelper.ensureChannels(applicationContext)

        val payload = HashMap(message.data)
        message.notification?.let { notif ->
            if (!payload.containsKey(BackgroundNotificationWorker.KEY_TITLE) && !notif.title.isNullOrBlank()) {
                payload[BackgroundNotificationWorker.KEY_TITLE] = notif.title.orEmpty()
            }
            if (!payload.containsKey(BackgroundNotificationWorker.KEY_BODY) && !notif.body.isNullOrBlank()) {
                payload[BackgroundNotificationWorker.KEY_BODY] = notif.body.orEmpty()
            }
        }
        if (!payload.containsKey(BackgroundNotificationWorker.KEY_EVENT_ID)) {
            val fallbackEventId = payload[BackgroundNotificationWorker.KEY_NOTIFICATION_ID]
                ?.takeIf { it.isNotBlank() }
                ?: payload[BackgroundNotificationWorker.KEY_MESSAGE_ID]?.takeIf { it.isNotBlank() }
                ?: message.messageId.orEmpty()
            if (fallbackEventId.isNotBlank()) {
                payload[BackgroundNotificationWorker.KEY_EVENT_ID] = fallbackEventId
            }
        }

        when (payload[BackgroundNotificationWorker.KEY_TYPE]) {
            "INCOMING_CALL" -> {
                val callId = payload[BackgroundNotificationWorker.KEY_CALL_ID].orEmpty()
                if (callId.isNotBlank() &&
                    CallNotificationHelper.markEventNotifiedIfNew(applicationContext, "call_$callId")
                ) {
                    CallNotificationHelper.showIncomingCallNotification(
                        context = applicationContext,
                        callId = callId,
                        channelId = payload[BackgroundNotificationWorker.KEY_CHANNEL_ID].orEmpty(),
                        callerId = payload[BackgroundNotificationWorker.KEY_CALLER_ID].orEmpty(),
                        callerName = payload[BackgroundNotificationWorker.KEY_CALLER_NAME].orEmpty(),
                        callerAvatar = payload[BackgroundNotificationWorker.KEY_CALLER_AVATAR].orEmpty()
                    )
                }
                BackgroundNotificationScheduler.enqueueFcmPush(applicationContext, payload)
            }

            "CALL_ENDED" -> {
                CallNotificationHelper.dismissIncomingCallNotification(
                    context = applicationContext,
                    callId = payload[BackgroundNotificationWorker.KEY_CALL_ID].orEmpty()
                )
            }

            else -> {
                if (payload.isNotEmpty()) {
                    BackgroundNotificationScheduler.enqueueFcmPush(applicationContext, payload)
                }
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "LitproFcmService"
    }
}
