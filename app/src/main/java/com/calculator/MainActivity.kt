package com.calculator

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.calculator.core.data.settings.UserSettings
import com.calculator.core.designsystem.theme.CalculatorTheme
import com.calculator.feature.settings.SettingsViewModel
import com.calculator.navigation.CalculatorNavHost
import com.calculator.navigation.ShortcutRequest
import dagger.hilt.android.AndroidEntryPoint

/**
 * Single Activity hosting the entire Compose UI tree.
 *
 * Responsibilities are intentionally limited:
 *  1. Install the SplashScreen API before `super.onCreate` so the system
 *     splash transitions cleanly into the Compose content.
 *  2. Enable edge-to-edge so the app draws behind the status and
 *     navigation bars (the design system applies the appropriate
 *     window-insets handling per screen).
 *  3. Wire the root [CalculatorNavHost] inside the [CalculatorTheme].
 *
 * All UI state lives in Composables and ViewModels; this Activity holds
 * no business logic.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val settingsViewModel: SettingsViewModel by viewModels()

    // Not saved: after a config change or process restore the back stack
    // already shows the tool, so the request must not run again.
    private var shortcut by mutableStateOf<ShortcutRequest?>(null)
    private var shortcutSerial = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        // Must be called before super.onCreate. The splash stays up until
        // the saved settings are read, so the first frame already uses
        // the saved theme (no light flash for a user who chose Dark).
        installSplashScreen().setKeepOnScreenCondition { settingsViewModel.settings.value == null }

        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Launcher shortcuts pass an extra so the nav host can open that
        // tool. Only on a fresh start: after the process was killed, the
        // restored back stack already shows where the user was.
        if (savedInstanceState == null) requestShortcut(intent)

        setContent {
            ThemedCalculatorRoot(shortcut = shortcut, viewModel = settingsViewModel)
        }
    }

    // The activity is singleTask, so a shortcut tapped while the app is
    // open arrives here and not in onCreate.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestShortcut(intent)
    }

    private fun requestShortcut(intent: Intent?) {
        val destination = intent?.getStringExtra(SHORTCUT_DESTINATION) ?: return
        shortcut = ShortcutRequest(destination, ++shortcutSerial)
    }

    companion object {
        const val SHORTCUT_DESTINATION = "com.calculator.SHORTCUT_DESTINATION"
    }
}

/**
 * Reads [SettingsViewModel] for the persisted theme + dynamicColor
 * choices, then wraps the nav host in a configured [CalculatorTheme].
 */
@Composable
private fun ThemedCalculatorRoot(
    shortcut: ShortcutRequest?,
    viewModel: SettingsViewModel,
) {
    // Nothing is drawn until the settings load; the splash covers it.
    val settings = viewModel.settings.collectAsStateWithLifecycle().value ?: return
    val darkTheme =
        when (settings.theme) {
            UserSettings.ThemeOption.System -> isSystemInDarkTheme()
            UserSettings.ThemeOption.Light -> false
            UserSettings.ThemeOption.Dark -> true
        }
    // enableEdgeToEdge() in onCreate follows the system night mode. Set
    // the bar icons again from the app's own theme, so a Dark app on a
    // light phone does not get dark icons on a dark bar.
    val activity = LocalActivity.current as? ComponentActivity
    LaunchedEffect(activity, darkTheme) {
        val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme }
        activity?.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
    CalculatorTheme(
        darkTheme = darkTheme,
        dynamicColor = settings.dynamicColor,
    ) {
        CalculatorNavHost(shortcut = shortcut)
    }
}
