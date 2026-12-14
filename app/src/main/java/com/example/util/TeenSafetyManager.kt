package com.example.util

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Data class representing Teen & Minor Safety preferences.
 */
data class TeenSafetyConfig(
    val isTeenModeEnabled: Boolean = false,
    val isStrictContentFilterActive: Boolean = true,
    val isDirectMessagesRestrictedToFriends: Boolean = true,
    val isLocationHidden: Boolean = true,
    val dailyScreenTimeLimitMinutes: Int = 120, // 2 hours
    val isNightLockEnabled: Boolean = true, // Lock late night access (10 PM to 6 AM)
    val requireParentalPin: Boolean = false,
    val parentalPinCode: String = ""
)

/**
 * TeenSafetyManager: Handles age protection, parental controls,
 * and safe browsing filters for teenage users.
 */
class TeenSafetyManager private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("teen_safety_preferences", Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<TeenSafetyConfig> = _config.asStateFlow()

    private fun loadConfig(): TeenSafetyConfig {
        return TeenSafetyConfig(
            isTeenModeEnabled = prefs.getBoolean("teen_mode_enabled", false),
            isStrictContentFilterActive = prefs.getBoolean("strict_filter_active", true),
            isDirectMessagesRestrictedToFriends = prefs.getBoolean("dm_restricted", true),
            isLocationHidden = prefs.getBoolean("location_hidden", true),
            dailyScreenTimeLimitMinutes = prefs.getInt("screen_time_limit", 120),
            isNightLockEnabled = prefs.getBoolean("night_lock_enabled", true),
            requireParentalPin = prefs.getBoolean("require_pin", false),
            parentalPinCode = prefs.getString("pin_code", "") ?: ""
        )
    }

    fun updateConfig(newConfig: TeenSafetyConfig) {
        prefs.edit().apply {
            putBoolean("teen_mode_enabled", newConfig.isTeenModeEnabled)
            putBoolean("strict_filter_active", newConfig.isStrictContentFilterActive)
            putBoolean("dm_restricted", newConfig.isDirectMessagesRestrictedToFriends)
            putBoolean("location_hidden", newConfig.isLocationHidden)
            putInt("screen_time_limit", newConfig.dailyScreenTimeLimitMinutes)
            putBoolean("night_lock_enabled", newConfig.isNightLockEnabled)
            putBoolean("require_pin", newConfig.requireParentalPin)
            putString("pin_code", newConfig.parentalPinCode)
            apply()
        }
        _config.value = newConfig
    }

    fun setTeenMode(enabled: Boolean) {
        val updated = _config.value.copy(isTeenModeEnabled = enabled)
        updateConfig(updated)
    }

    fun isContentAllowedForTeen(text: String): Boolean {
        if (!_config.value.isTeenModeEnabled || !_config.value.isStrictContentFilterActive) {
            return true
        }
        val blockedTerms = listOf(
            "bet", "gambling", "crypto scam", "ponzi", "casino",
            "18+", "nsfw", "violence", "adult", "prohibited"
        )
        return blockedTerms.none { text.contains(it, ignoreCase = true) }
    }

    companion object {
        @Volatile
        private var INSTANCE: TeenSafetyManager? = null

        fun getInstance(context: Context): TeenSafetyManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: TeenSafetyManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
