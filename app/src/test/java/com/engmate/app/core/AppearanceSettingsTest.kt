package com.engmate.app.core

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.engmate.app.core.datastore.AppearanceSettings
import com.engmate.app.core.datastore.ThemeMode
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** Light/dark appearance setting (E05). */
class AppearanceSettingsTest {
    @Test fun modeResolvesAgainstThePhoneSetting() {
        assertTrue(ThemeMode.SYSTEM.isDark(systemDark = true)); assertFalse(ThemeMode.SYSTEM.isDark(systemDark = false))
        assertTrue(ThemeMode.DARK.isDark(systemDark = false)); assertFalse(ThemeMode.LIGHT.isDark(systemDark = true))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.from(null)); assertEquals(ThemeMode.SYSTEM, ThemeMode.from("purple"))
        assertEquals(ThemeMode.DARK, ThemeMode.from("DARK"))
    }

    @Test fun choiceIsStoredAndReadBack() = runBlocking {
        val dir = Files.createTempDirectory("appearance").toFile()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val store = PreferenceDataStoreFactory.create(scope = scope) { File(dir, "settings.preferences_pb") }
            val settings = AppearanceSettings(store)
            assertEquals(ThemeMode.SYSTEM, settings.themeMode.first())
            settings.setThemeMode(ThemeMode.DARK)
            assertEquals(ThemeMode.DARK, settings.themeMode.first())
        } finally { scope.cancel(); dir.deleteRecursively() }
    }
}
