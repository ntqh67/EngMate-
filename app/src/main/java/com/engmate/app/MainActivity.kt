package com.engmate.app
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import com.engmate.app.core.datastore.AppearanceSettings
import com.engmate.app.core.ui.theme.EngMateTheme
import androidx.compose.runtime.*
import com.engmate.app.navigation.EngMateApp
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var appearance: AppearanceSettings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Read once up front so a dark choice does not flash light on start; later changes come from the flow.
        val initial = runBlocking { appearance.themeMode.first() }
        setContent {
            val mode by appearance.themeMode.collectAsState(initial)
            val dark = mode.isDark(isSystemInDarkTheme())
            // Status and navigation bar icons follow the app's appearance, not only the phone's.
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            EngMateTheme(darkTheme = dark) {
                EngMateApp()
            }
        }
    }
}
