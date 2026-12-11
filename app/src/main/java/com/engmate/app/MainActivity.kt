package com.engmate.app
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.engmate.app.core.datastore.AppearanceSettings
import com.engmate.app.core.datastore.FirstRunSettings
import com.engmate.app.core.ui.theme.EngMateTheme
import com.engmate.app.feature.auth.presentation.onboarding.OnboardingScreen
import com.engmate.app.navigation.EngMateApp
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var appearance: AppearanceSettings
    @Inject lateinit var firstRun: FirstRunSettings

    override fun onCreate(savedInstanceState: Bundle?) {
        // The splash (logo on the app background) stays until the first frame is drawn.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Read once up front so a dark choice does not flash light, and the intro decision is known before the first frame.
        val (initialMode, onboardingDone) = runBlocking { appearance.themeMode.first() to firstRun.onboardingDone.first() }
        setContent {
            val mode by appearance.themeMode.collectAsState(initialMode)
            val dark = mode.isDark(isSystemInDarkTheme())
            // Status and navigation bar icons follow the app's appearance, not only the phone's.
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            var showIntro by rememberSaveable { mutableStateOf(!onboardingDone) }
            var openSignIn by rememberSaveable { mutableStateOf(false) }
            EngMateTheme(darkTheme = dark) {
                if (showIntro) OnboardingScreen(onFinish = { signIn ->
                    lifecycleScope.launch { firstRun.finishOnboarding() }
                    openSignIn = signIn
                    showIntro = false
                })
                else EngMateApp(openSignIn = openSignIn)
            }
        }
    }
}
