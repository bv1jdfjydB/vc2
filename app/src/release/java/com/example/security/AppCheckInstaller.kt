package com.example.security

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

object AppCheckInstaller {
    fun install() {
        try {
            Firebase.appCheck.installAppCheckProviderFactory(
                PlayIntegrityAppCheckProviderFactory.getInstance()
            )
            Log.d("AppCheckInstaller", "Installed PlayIntegrityAppCheckProviderFactory")
        } catch (e: Exception) {
            Log.e("AppCheckInstaller", "Failed to install Play Integrity App Check provider", e)
        }
    }
}
