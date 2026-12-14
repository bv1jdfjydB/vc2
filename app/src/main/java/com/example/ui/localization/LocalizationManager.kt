package com.example.ui.localization

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import java.util.Locale

data class SupportedLanguage(
    val code: String,
    val nativeName: String,
    val englishName: String,
    val flag: String,
    val isRtl: Boolean = (code == "ar" || code == "ur" || code == "fa" || code == "he")
)

object LocalizationRegistry {
    val defaultLanguage = SupportedLanguage("ar", "العربية", "Arabic", "🇩🇿", isRtl = true)

    val supportedLanguages = listOf(
        SupportedLanguage("ar", "العربية", "Arabic", "🇩🇿", isRtl = true),
        SupportedLanguage("en", "English", "English", "🇬🇧"),
        SupportedLanguage("fr", "Français", "French", "🇫🇷"),
        SupportedLanguage("es", "Español", "Spanish", "🇪🇸"),
        SupportedLanguage("ru", "Русский", "Russian", "🇷🇺"),
        SupportedLanguage("zh", "中文", "Chinese", "🇨🇳"),
        SupportedLanguage("de", "Deutsch", "German", "🇩🇪"),
        SupportedLanguage("tr", "Türkçe", "Turkish", "🇹🇷"),
        SupportedLanguage("it", "Italiano", "Italian", "🇮🇹"),
        SupportedLanguage("pt", "Português", "Portuguese", "🇵🇹"),
        SupportedLanguage("ja", "日本語", "Japanese", "🇯🇵"),
        SupportedLanguage("ko", "한국어", "Korean", "🇰🇷"),
        SupportedLanguage("hi", "हिन्दी", "Hindi", "🇮🇳"),
        SupportedLanguage("id", "Bahasa Indonesia", "Indonesian", "🇮🇩"),
        SupportedLanguage("sw", "Kiswahili", "Swahili", "🇰🇪"),
        SupportedLanguage("nl", "Nederlands", "Dutch", "🇳🇱"),
        SupportedLanguage("pl", "Polski", "Polish", "🇵🇱"),
        SupportedLanguage("sv", "Svenska", "Swedish", "🇸🇪"),
        SupportedLanguage("ur", "اردو", "Urdu", "🇵🇰", isRtl = true),
        SupportedLanguage("vi", "Tiếng Việt", "Vietnamese", "🇻🇳")
    )

    fun findLanguage(code: String): SupportedLanguage {
        return supportedLanguages.find { it.code.equals(code, ignoreCase = true) } ?: defaultLanguage
    }
}

val LocalAppLanguage = compositionLocalOf { LocalizationRegistry.defaultLanguage }

class LocalizationManager private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("bizconnect_localization_prefs", Context.MODE_PRIVATE)

    private val _currentLanguage: MutableState<SupportedLanguage> = mutableStateOf(
        LocalizationRegistry.findLanguage(prefs.getString("selected_lang", "ar") ?: "ar")
    )

    val currentLanguage: State<SupportedLanguage> get() = _currentLanguage

    fun setLanguage(context: Context, languageCode: String) {
        val lang = LocalizationRegistry.findLanguage(languageCode)
        prefs.edit().putString("selected_lang", lang.code).apply()
        _currentLanguage.value = lang

        updateContextLocale(context, lang.code)
    }

    fun updateContextLocale(context: Context, languageCode: String): Context {
        val locale = Locale(languageCode)
        Locale.setDefault(locale)

        val config = Configuration(context.resources.configuration)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            config.setLocales(LocaleList(locale))
        } else {
            @Suppress("DEPRECATION")
            config.locale = locale
        }

        return context.createConfigurationContext(config)
    }

    companion object {
        @Volatile
        private var INSTANCE: LocalizationManager? = null

        fun getInstance(context: Context): LocalizationManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: LocalizationManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}

@Composable
fun LocalizationProvider(
    localizationManager: LocalizationManager,
    content: @Composable () -> Unit
) {
    val currentLang = localizationManager.currentLanguage.value
    val context = LocalContext.current
    val locale = Locale(currentLang.code)

    val configuration = LocalConfiguration.current
    val updatedConfig = rememberConfigurationWithLocale(configuration, locale)
    val layoutDirection = if (currentLang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val localizedStrings = AppLocalization.stringsFor(currentLang.code)

    CompositionLocalProvider(
        LocalAppLanguage provides currentLang,
        LocalStrings provides localizedStrings,
        LocalLayoutDirection provides layoutDirection,
        LocalConfiguration provides updatedConfig,
        content = content
    )
}

@Composable
private fun rememberConfigurationWithLocale(
    configuration: Configuration,
    locale: Locale
): Configuration {
    val newConfig = Configuration(configuration)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        newConfig.setLocales(LocaleList(locale))
    } else {
        @Suppress("DEPRECATION")
        newConfig.locale = locale
    }
    return newConfig
}
