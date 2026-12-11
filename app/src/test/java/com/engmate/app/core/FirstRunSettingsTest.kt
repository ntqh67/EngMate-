package com.engmate.app.core

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.engmate.app.core.datastore.FirstRunSettings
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

/** The onboarding pages are shown once per device. */
class FirstRunSettingsTest {
    @Test fun onboardingIsShownUntilFinished() = runBlocking {
        val dir = Files.createTempDirectory("first-run").toFile()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val file = File(dir, "settings.preferences_pb")
            val settings = FirstRunSettings(PreferenceDataStoreFactory.create(scope = scope) { file })
            assertFalse(settings.onboardingDone.first())
            settings.finishOnboarding()
            assertTrue(settings.onboardingDone.first())
        } finally { scope.cancel(); dir.deleteRecursively() }
    }
}
