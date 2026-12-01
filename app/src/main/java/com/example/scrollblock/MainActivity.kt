package com.example.scrollblock

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.scrollblock.i18n.LanguageManager
import com.example.scrollblock.preferences.BlockPreferences
import com.example.scrollblock.theme.ScrollBlockTheme
import com.example.scrollblock.ui.main.MainScreenViewModel
import com.example.scrollblock.ui.main.PreviewMainScreen
import com.example.scrollblock.ui.onboarding.OnboardingConsentScreen
import com.example.scrollblock.updater.UpdateManager
import com.example.scrollblock.widget.ShortBanWidgetUpdater

class MainActivity : ComponentActivity() {

    private val viewModel: MainScreenViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LanguageManager.init(applicationContext)
        UpdateManager.cleanupInstalledApks(applicationContext, forceAll = false)
        ShortBanWidgetUpdater.updateAllWidgets(applicationContext)

        enableEdgeToEdge()

        setContent {
            val currentLang by LanguageManager.currentLanguage.collectAsStateWithLifecycle()
            val themeModeStr by viewModel.themeMode.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val isDark = when (themeModeStr) {
                BlockPreferences.THEME_DARK -> true
                BlockPreferences.THEME_LIGHT -> false
                else -> systemDark
            }
            val strings = LanguageManager.getStrings(currentLang)

            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
                }
            }

            CompositionLocalProvider(LanguageManager.LocalAppStrings provides strings) {
                key(currentLang) {
                    ScrollBlockTheme {
                        val hasCompletedOnboarding by viewModel.hasCompletedOnboarding.collectAsStateWithLifecycle()
                        val rootBg = if (isDark) Color(0xFF0B1110) else Color(0xFFF8FAFC)

                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = rootBg
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .safeDrawingPadding()
                            ) {
                                Crossfade(
                                    targetState = hasCompletedOnboarding,
                                    label = "screen_crossfade"
                                ) { completed ->
                                    if (!completed) {
                                        OnboardingConsentScreen(
                                            onComplete = { viewModel.completeOnboarding() }
                                        )
                                    } else {
                                        PreviewMainScreen(viewModel = viewModel)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshServiceStatus()
        UpdateManager.cleanupInstalledApks(applicationContext)
        ShortBanWidgetUpdater.updateAllWidgets(applicationContext)
    }
}
