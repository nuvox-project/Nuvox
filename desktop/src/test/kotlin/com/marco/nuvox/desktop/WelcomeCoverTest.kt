package com.marco.nuvox.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.use
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.marco.nuvox.data.JsonFileKeyValueStore
import com.marco.nuvox.ui.WelcomeCoverScreen
import com.marco.nuvox.ui.nuvoxAndroidWelcomeConfig
import com.marco.nuvox.ui.nuvoxDesktopWelcomeConfig
import com.marco.nuvox.ui.nuvoxTubeWelcomeConfig
import com.marco.nuvox.ui.shouldShowWelcomeCover
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WelcomeCoverTest {
    @get:Rule
    val temp = TemporaryFolder()

    @After
    fun tearDown() {
        DesktopPreferences.reloadFromStore(null)
    }

    @Test
    fun shouldShowWelcomeCoverEvaluatesAllCombinations() {
        assertTrue(shouldShowWelcomeCover(hasSeen = false, showOnStartup = false))
        assertTrue(shouldShowWelcomeCover(hasSeen = false, showOnStartup = true))
        assertFalse(shouldShowWelcomeCover(hasSeen = true, showOnStartup = false))
        assertTrue(shouldShowWelcomeCover(hasSeen = true, showOnStartup = true))
    }

    @Test
    fun variantConfigsMatchDesktopAndroidAndTubeExpectations() {
        val desktop = nuvoxDesktopWelcomeConfig("2.1.0")
        assertEquals("Nuvox", desktop.appName)
        assertEquals("2.1.0", desktop.versionName)
        assertEquals("Empezar a escuchar", desktop.primaryActionLabel)
        assertEquals("Importar desde link", desktop.secondaryActionLabel)
        assertEquals(4, desktop.highlights.size)
        assertTrue(desktop.highlights.all { it.title.isNotBlank() && it.description.isNotBlank() })
        assertTrue(desktop.highlights.any { it.description.contains("libmpv", ignoreCase = true) })

        val android = nuvoxAndroidWelcomeConfig("3.0.8")
        assertEquals("Nuvox", android.appName)
        assertEquals("3.0.8", android.versionName)
        assertEquals("Empezar a escuchar", android.primaryActionLabel)
        assertEquals("Importar desde link", android.secondaryActionLabel)
        assertEquals(4, android.highlights.size)
        assertTrue(android.highlights.all { it.title.isNotBlank() && it.description.isNotBlank() })

        val androidNoSecondary = nuvoxAndroidWelcomeConfig("  ", includeSecondaryAction = false)
        assertNull(androidNoSecondary.versionName)
        assertNull(androidNoSecondary.secondaryActionLabel)

        val tube = nuvoxTubeWelcomeConfig("1.1.0")
        assertEquals("NuvoxTube", tube.appName)
        assertEquals("1.1.0", tube.versionName)
        assertEquals("Empezar a ver", tube.primaryActionLabel)
        assertNull(tube.secondaryActionLabel)
        assertEquals(4, tube.highlights.size)
        assertTrue(tube.highlights.all { it.title.isNotBlank() && it.description.isNotBlank() })
    }

    @Test
    fun desktopPreferencesPersistsAndReloadsWelcomeCoverFlags() {
        val prefsFile = temp.newFile("desktop_playback.json")
        DesktopPreferences.reloadFromStore(JsonFileKeyValueStore(prefsFile))

        assertFalse(DesktopPreferences.hasSeenWelcomeCover)
        assertFalse(DesktopPreferences.showWelcomeOnStartup)
        assertTrue(
            shouldShowWelcomeCover(
                DesktopPreferences.hasSeenWelcomeCover,
                DesktopPreferences.showWelcomeOnStartup
            )
        )

        DesktopPreferences.updateWelcomeCover(hasSeen = true, showOnStartup = false)
        assertTrue(DesktopPreferences.hasSeenWelcomeCover)
        assertFalse(DesktopPreferences.showWelcomeOnStartup)

        // Recarga desde disco con una instancia nueva del store
        DesktopPreferences.reloadFromStore(JsonFileKeyValueStore(prefsFile))
        assertTrue(DesktopPreferences.hasSeenWelcomeCover)
        assertFalse(DesktopPreferences.showWelcomeOnStartup)
        assertFalse(
            shouldShowWelcomeCover(
                DesktopPreferences.hasSeenWelcomeCover,
                DesktopPreferences.showWelcomeOnStartup
            )
        )

        DesktopPreferences.updateShowWelcomeOnStartup(true)
        DesktopPreferences.reloadFromStore(JsonFileKeyValueStore(prefsFile))
        assertTrue(DesktopPreferences.hasSeenWelcomeCover)
        assertTrue(DesktopPreferences.showWelcomeOnStartup)
        assertTrue(
            shouldShowWelcomeCover(
                DesktopPreferences.hasSeenWelcomeCover,
                DesktopPreferences.showWelcomeOnStartup
            )
        )
    }

    @Test
    fun welcomeCoverRendersInNarrowAndWideLayouts() {
        val configs = listOf(
            nuvoxDesktopWelcomeConfig("2.1.0"),
            nuvoxAndroidWelcomeConfig("3.0.8"),
            nuvoxTubeWelcomeConfig("1.1.0")
        )
        val viewports = listOf(390 to 844, 1200 to 800)
        for (config in configs) {
            for ((width, height) in viewports) {
                val dark = width > 600
                ImageComposeScene(width = width, height = height, density = Density(1f)) {
                    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                        WelcomeCoverScreen(
                            config = config,
                            logo = { Box(Modifier.size(64.dp)) },
                            showOnStartup = false,
                            onShowOnStartupChange = {},
                            onPrimaryAction = {},
                            onSecondaryAction = if (config.secondaryActionLabel != null) ({}) else null
                        )
                    }
                }.use { scene ->
                    scene.render(0L)
                }
            }
        }
    }
}
