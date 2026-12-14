package com.example.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.util.Log

/**
 * Unbound lifecycle sentinel service used while a call is active so that
 * if the user swipes/kills the app from recents (onTaskRemoved) or the OS destroys the process,
 * the Agora RTC channel and RtcEngine are immediately released.
 */
class CallLifecycleService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        Log.i(TAG, "App task removed while call active; releasing Agora RTC engine")
        VoiceRoomService.getInstance(applicationContext).destroy()
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        VoiceRoomService.getInstance(applicationContext).destroy()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "CallLifecycleService"

        fun start(context: Context) {
            try {
                context.startService(Intent(context, CallLifecycleService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "Could not start CallLifecycleService: ${e.message}")
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, CallLifecycleService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "Could not stop CallLifecycleService: ${e.message}")
            }
        }
    }
}
