package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppThemeMode(
    val titleEn: String,
    val titleAr: String,
    val descriptionEn: String,
    val descriptionAr: String
) {
    DARK(
        titleEn = "Dark Theme",
        titleAr = "الوضع الداكن",
        descriptionEn = "Sleek OLED dark theme with frosted glass accents.",
        descriptionAr = "مظهر داكن مريح للعين مع تأثيرات الزجاج المصنفر وتوفير بطارية الشاشة."
    ),
    LIGHT(
        titleEn = "Light Theme",
        titleAr = "الوضع الفاتح",
        descriptionEn = "Clean high-contrast white & slate canvas for daytime readability.",
        descriptionAr = "مظهر ناصع ومشرق مع تباين عالي لقراءة مريحة أثناء النهار والضوء الساطع."
    ),
    SYSTEM(
        titleEn = "System Default",
        titleAr = "مطابقة إعدادات النظام",
        descriptionEn = "Automatically switch between light and dark based on your Android device's settings.",
        descriptionAr = "يتكيف تلقائياً مع وضع النظام (نهاري/ليلي) المضبوط في إعدادات الهاتف."
    )
}

object ThemeManager {
    private const val PREFS_NAME = "app_theme_preferences_v3"
    private const val KEY_THEME_MODE = "saved_theme_mode"
    private const val KEY_HIGH_CONTRAST = "saved_high_contrast"

    private var sharedPreferences: SharedPreferences? = null

    private val _themeMode = MutableStateFlow(AppThemeMode.DARK)
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _isHighContrast = MutableStateFlow(false)
    val isHighContrast: StateFlow<Boolean> = _isHighContrast.asStateFlow()

    fun init(context: Context) {
        if (sharedPreferences == null) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            sharedPreferences = prefs

            val savedModeName = prefs.getString(KEY_THEME_MODE, AppThemeMode.DARK.name)
            val initialMode = try {
                AppThemeMode.valueOf(savedModeName ?: AppThemeMode.DARK.name)
            } catch (_: Exception) {
                AppThemeMode.DARK
            }
            _themeMode.value = initialMode
            _isHighContrast.value = prefs.getBoolean(KEY_HIGH_CONTRAST, false)
        }
    }

    val isDark: Boolean
        get() = _themeMode.value == AppThemeMode.DARK

    fun isDarkResolved(systemInDark: Boolean): Boolean {
        return when (_themeMode.value) {
            AppThemeMode.DARK -> true
            AppThemeMode.LIGHT -> false
            AppThemeMode.SYSTEM -> systemInDark
        }
    }

    fun toggleTheme(context: Context? = null, systemInDark: Boolean = false) {
        val currentlyDark = isDarkResolved(systemInDark)
        val nextMode = if (currentlyDark) AppThemeMode.LIGHT else AppThemeMode.DARK
        setThemeMode(nextMode, context)
    }

    fun setThemeMode(mode: AppThemeMode, context: Context? = null) {
        _themeMode.value = mode
        val prefs = context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?: sharedPreferences
        prefs?.edit()?.putString(KEY_THEME_MODE, mode.name)?.apply()
    }

    fun toggleHighContrast(context: Context? = null) {
        setHighContrast(!_isHighContrast.value, context)
    }

    fun setHighContrast(enabled: Boolean, context: Context? = null) {
        _isHighContrast.value = enabled
        val prefs = context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?: sharedPreferences
        prefs?.edit()?.putBoolean(KEY_HIGH_CONTRAST, enabled)?.apply()
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Compose wrapper component to apply Theme immediately and update system bar icons live.
 */
@Composable
fun BizConnectThemeManager(
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    ThemeManager.init(context)

    val themeMode by ThemeManager.themeMode.collectAsState()
    val highContrast by ThemeManager.isHighContrast.collectAsState()
    val systemInDark = isSystemInDarkTheme()

    val effectiveDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> systemInDark
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = context.findActivity()?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !effectiveDark
            controller.isAppearanceLightNavigationBars = !effectiveDark
        }
    }

    BizConnectTheme(
        darkTheme = effectiveDark,
        highContrast = highContrast,
        content = content
    )
}
