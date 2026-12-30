package ru.yarsu.mobileai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import ru.yarsu.mobileai.ui.AppPreferences
import ru.yarsu.mobileai.ui.AppRoot
import ru.yarsu.mobileai.ui.LocalAppLanguage
import ru.yarsu.mobileai.ui.theme.TestCnnTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val systemDark = isSystemInDarkTheme()
            var useSystemTheme by remember { mutableStateOf(AppPreferences.isUseSystemTheme(this)) }
            var customDarkTheme by remember { mutableStateOf(AppPreferences.isDarkTheme(this)) }
            var language by remember { mutableStateOf(AppPreferences.getLanguage(this)) }

            val effectiveDarkTheme = if (useSystemTheme) systemDark else customDarkTheme

            CompositionLocalProvider(LocalAppLanguage provides language) {
                TestCnnTheme(darkTheme = effectiveDarkTheme) {
                    AppRoot(
                        isDarkTheme = effectiveDarkTheme,
                        useSystemTheme = useSystemTheme,
                        onToggleSystemTheme = { enabled ->
                            useSystemTheme = enabled
                            AppPreferences.setUseSystemTheme(this, enabled)
                        },
                        onToggleTheme = {
                            val next = !effectiveDarkTheme
                            useSystemTheme = false
                            customDarkTheme = next
                            AppPreferences.setUseSystemTheme(this, false)
                            AppPreferences.setDarkTheme(this, next)
                        },
                        onSelectLanguage = { next ->
                            language = next
                            AppPreferences.setLanguage(this, next)
                        },
                    )
                }
            }
        }
    }
}
