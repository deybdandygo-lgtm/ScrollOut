package com.personal.LessScreen.data.preferences

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import com.personal.LessScreen.ui.theme.resolveDarkTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ThemeModePreferencesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `fromStorageValue defaults to SYSTEM for null, blank, or unknown values`() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorageValue(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorageValue(""))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorageValue("   "))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorageValue("sepia"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorageValue("system"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromStorageValue("LIGHT"))
        assertEquals(ThemeMode.DARK, ThemeMode.fromStorageValue(" dark "))
    }

    @Test
    fun `next cycles SYSTEM to LIGHT to DARK to SYSTEM`() {
        assertEquals(ThemeMode.LIGHT, ThemeMode.SYSTEM.next())
        assertEquals(ThemeMode.DARK, ThemeMode.LIGHT.next())
        assertEquals(ThemeMode.SYSTEM, ThemeMode.DARK.next())
    }

    @Test
    fun `resolveDarkTheme respects SYSTEM and explicit overrides`() {
        assertFalse(resolveDarkTheme(ThemeMode.SYSTEM, isSystemDark = false))
        assertTrue(resolveDarkTheme(ThemeMode.SYSTEM, isSystemDark = true))
        assertFalse(resolveDarkTheme(ThemeMode.LIGHT, isSystemDark = true))
        assertFalse(resolveDarkTheme(ThemeMode.LIGHT, isSystemDark = false))
        assertTrue(resolveDarkTheme(ThemeMode.DARK, isSystemDark = false))
        assertTrue(resolveDarkTheme(ThemeMode.DARK, isSystemDark = true))
    }

    @Test
    fun `PreferencesManager defaults to SYSTEM and persists ThemeMode round-trips`() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { tempFolder.newFile("theme_mode_test.preferences_pb") },
        )
        val manager = PreferencesManager(
            dataStore = dataStore,
            appScope = backgroundScope,
        )

        assertEquals(ThemeMode.SYSTEM, manager.themeMode.first())

        manager.setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, manager.themeMode.first { it == ThemeMode.LIGHT })

        manager.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, manager.themeMode.first { it == ThemeMode.DARK })

        manager.setThemeMode(ThemeMode.SYSTEM)
        assertEquals(ThemeMode.SYSTEM, manager.themeMode.first { it == ThemeMode.SYSTEM })

        // Corrupt/unrecognized raw value falls back safely to SYSTEM.
        manager.setThemeMode(ThemeMode.DARK)
        manager.themeMode.first { it == ThemeMode.DARK }
        dataStore.edit { prefs ->
            prefs[PreferencesManager.KEY_THEME_MODE] = "unexpected_value"
        }
        assertEquals(ThemeMode.SYSTEM, manager.themeMode.first { it == ThemeMode.SYSTEM })
    }
}
