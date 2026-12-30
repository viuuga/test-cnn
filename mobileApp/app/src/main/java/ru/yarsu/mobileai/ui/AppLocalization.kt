package ru.yarsu.mobileai.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

enum class AppLanguage(val id: String, val displayName: String) {
    RU("ru", "Русский"),
    EN("en", "English"),
    ;

    fun tr(ru: String, en: String): String = if (this == EN) en else ru

    companion object {
        fun fromId(id: String?): AppLanguage = entries.firstOrNull { it.id == id } ?: EN
    }
}

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.EN }

@Composable
@ReadOnlyComposable
fun tr(ru: String, en: String): String = LocalAppLanguage.current.tr(ru, en)

object AppPreferences {
    private const val PREFS_NAME = "test_cnn_app_prefs"
    private const val KEY_USE_SYSTEM_THEME = "use_system_theme"
    private const val KEY_DARK_THEME = "dark_theme"
    private const val KEY_LANGUAGE = "language"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isUseSystemTheme(context: Context): Boolean =
        prefs(context).getBoolean(KEY_USE_SYSTEM_THEME, true)

    fun setUseSystemTheme(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_USE_SYSTEM_THEME, enabled).apply()
    }

    fun isDarkTheme(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DARK_THEME, false)

    fun setDarkTheme(context: Context, dark: Boolean) {
        prefs(context).edit().putBoolean(KEY_DARK_THEME, dark).apply()
    }

    fun getLanguage(context: Context): AppLanguage =
        AppLanguage.fromId(prefs(context).getString(KEY_LANGUAGE, AppLanguage.EN.id))

    fun setLanguage(context: Context, language: AppLanguage) {
        prefs(context).edit().putString(KEY_LANGUAGE, language.id).apply()
    }
}
