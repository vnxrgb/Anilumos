package com.anilili.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anilili.data.settings.SettingsStore
import com.anilili.data.settings.ThemeBackground
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** CI-only configuration of the actual application theme, not just Android night mode. */
@RunWith(AndroidJUnit4::class)
class TabletThemeSetupTest {
    @Test fun configureTheme() {
        val args = InstrumentationRegistry.getArguments()
        val theme = ThemeBackground.valueOf(requireNotNull(args.getString("tabletTheme")))
        // Let application settings initialization settle before persisting the test preference.
        Thread.sleep(2000)
        SettingsStore.setThemeBackground(theme)
        if (args.getString("tabletReducedEffects") == "true") {
            SettingsStore.setGlassBlur(0)
            SettingsStore.setGlassAmbient(0)
            SettingsStore.setHomeAmbientGlow(false)
            SettingsStore.setAppBackdropBlur(false)
        }
        Thread.sleep(2000)
        assertEquals(theme, SettingsStore.themeBackground.value)
    }
}
