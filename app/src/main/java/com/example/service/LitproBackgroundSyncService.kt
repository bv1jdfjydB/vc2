package com.example.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Play-Policy-compliant remoteMessaging foreground service started after the user's first verified login
 * so incoming direct messages, friend requests, and video calls continue triggering notifications while
 * the app is backgrounded.
 */
class LitproBackgroundSyncService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var syncJob: Job? = null
    private var activeUid: String? = null
    private var startedAtMs: Long = System.currentTimeMillis()
    private val notifiedMessageIds = LinkedHashSet<String>()
    private val notifiedFriendRequestIds = LinkedHashSet<String>()
    private val notifiedCallIds = LinkedHashSet<String>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val requestedUid = intent?.getStringExtra(EXTRA_UID)?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: Firebase.auth.currentUser?.uid

        if (requestedUid.isNullOrBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = CallNotificationHelper.buildBackgroundSyncNotification(this)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to elevate background sync service to foreground: ${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }

        if (activeUid != requestedUid || syncJob?.isActive != true) {
            startObservers(requestedUid)
        }
        return START_STICKY
    }

    private fun startObservers(uid: String) {
        syncJob?.cancel()
        activeUid = uid
        startedAtMs = System.currentTimeMillis()
        notifiedMessageIds.clear()
        notifiedFriendRequestIds.clear()
        notifiedCallIds.clear()

        val firestore = FirestoreService.getInstance(applicationContext)
        val db = com.example.data.local.AppDatabase.getDatabase(applicationContext)
        syncJob = serviceScope.launch {
            launch {
                firestore.observeAllUserMessages(uid).collect { messages ->
                    val minCreatedAt = System.currentTimeMillis() - 24L * 3600_000L
                    messages.forEach { msg ->
                        if (msg.receiverId == uid &&
                            !msg.isRead &&
                            !msg.isSelfDestructed &&
                            msg.createdAt >= minCreatedAt &&
                            notifiedMessageIds.add(msg.id) &&
                            CallNotificationHelper.markEventNotifiedIfNew(applicationContext, "msg_${msg.id}")
                        ) {
                            runCatching { db.messageDao().insertMessage(msg) }
                            val preview = CallNotificationHelper.formatIncomingMessagePreview(msg)
                            val resolvedSenderName = msg.senderName.trim().takeIf { it.isNotBlank() }
                                ?: runCatching { db.userDao().getUserByIdOnce(msg.senderId)?.name }.getOrNull()
                                    ?.trim()?.takeIf { it.isNotBlank() }
                                ?: "مستخدم litpro"
                            CallNotificationHelper.showMessageNotification(
                                context = applicationContext,
                                messageId = msg.id,
                                senderId = msg.senderId,
                                senderName = resolvedSenderName,
                                preview = preview
                            )
                            if (notifiedMessageIds.size > 200) {
                                notifiedMessageIds.iterator().let { it.next(); it.remove() }
                            }
                        }
                    }
                }
            }

            launch {
                firestore.observeIncomingFriendRequests(uid).collect { requests ->
                    val minCreatedAt = System.currentTimeMillis() - 24L * 3600_000L
                    requests.forEach { req ->
                        if (req.receiverId == uid &&
                            req.status == "PENDING" &&
                            req.createdAt >= minCreatedAt &&
                            notifiedFriendRequestIds.add(req.id) &&
                            CallNotificationHelper.markEventNotifiedIfNew(applicationContext, "freq_${req.id}")
                        ) {
                            CallNotificationHelper.showFriendRequestNotification(
                                context = applicationContext,
                                requestId = req.id,
                                senderId = req.senderId,
                                senderName = req.senderName.ifBlank { "مستخدم litpro" }
                            )
                        }
                    }
                }
            }

            launch {
                firestore.observeVideoCalls(uid).collect { calls ->
                    calls.forEach { call ->
                        if (call.calleeId == uid) {
                            if (call.status == "RINGING" &&
                                notifiedCallIds.add(call.callId) &&
                                CallNotificationHelper.markEventNotifiedIfNew(applicationContext, "call_${call.callId}")
                            ) {
                                CallNotificationHelper.showIncomingCallNotification(
                                    context = applicationContext,
                                    callId = call.callId,
                                    channelId = call.channelId,
                                    callerId = call.callerId,
                                    callerName = call.callerName,
                                    callerAvatar = call.callerAvatar
                                )
                            } else if (call.status in setOf("DECLINED", "ENDED", "MISSED", "CONNECTED")) {
                                CallNotificationHelper.dismissIncomingCallNotification(
                                    context = applicationContext,
                                    callId = call.callId
                                )
                            }
                        }
                    }
                }
            }

            launch {
                firestore.observeActivityNotifications(uid).collect { activities ->
                    val minCreatedAt = System.currentTimeMillis() - 24L * 3600_000L
                    activities.forEach { item ->
                        if (item.targetUserId == uid &&
                            item.actorId != uid &&
                            !item.isRead &&
                            item.createdAt >= minCreatedAt &&
                            CallNotificationHelper.markEventNotifiedIfNew(applicationContext, "act_${item.notificationId}")
                        ) {
                            if (item.type.equals("PROFILE_VISIT", ignoreCase = true)) {
                                CallNotificationHelper.showProfileVisitNotification(
                                    context = applicationContext,
                                    notificationId = item.notificationId,
                                    visitorId = item.actorId,
                                    visitorName = item.actorName.ifBlank { "مستخدم LAIT PRO" },
                                    visitorAvatar = item.actorAvatar,
                                    body = item.message.ifBlank { "قام بزيارة ملفك الشخصي 👀" }
                                )
                            } else {
                                CallNotificationHelper.showGenericNotification(
                                    context = applicationContext,
                                    eventId = item.notificationId,
                                    title = item.actorName.ifBlank { "LAIT PRO" },
                                    body = item.message
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        syncJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "LitproBgSyncService"
        private const val NOTIFICATION_ID = 77_101
        private const val EXTRA_UID = "extra_uid"
        private const val ACTION_STOP = "com.example.action.STOP_BG_SYNC"

        fun start(context: Context, uid: String) {
            if (uid.isBlank()) return
            val appCtx = context.applicationContext ?: context
            val intent = Intent(appCtx, LitproBackgroundSyncService::class.java).apply {
                putExtra(EXTRA_UID, uid)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appCtx.startForegroundService(intent)
                } else {
                    appCtx.startService(intent)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Background sync FGS start deferred: ${e.message}")
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext ?: context
            try {
                appCtx.stopService(Intent(appCtx, LitproBackgroundSyncService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "Failed stopping background sync service: ${e.message}")
            }
        }
    }
}
