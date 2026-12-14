package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles Decline button clicks from CallStyle incoming video call notifications.
 */
class CallActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_DECLINE_CALL) return
        val callId = intent.getStringExtra(CallNotificationHelper.EXTRA_CALL_ID).orEmpty()
        if (callId.isBlank()) return

        CallNotificationHelper.dismissIncomingCallNotification(context, callId)
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                FirestoreService.getInstance(appContext).updateVideoCallState(
                    callId = callId,
                    status = "DECLINED",
                    isCaller = false
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed declining call $callId from notification action", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "CallActionReceiver"
        const val ACTION_DECLINE_CALL = "com.example.action.DECLINE_CALL"
    }
}
