package com.example.security

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

object AppCheckInstaller {
    fun install() {
        try {
            Firebase.appCheck.installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d("AppCheckInstaller", "Installed DebugAppCheckProviderFactory")
        } catch (e: Exception) {
            Log.e("AppCheckInstaller", "Failed to install Debug App Check provider", e)
        }
    }
}
