package com.autotap.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchTargetTest {
    @Test
    fun parsePackageOnly() {
        val parsed = LaunchTarget.parse("com.android.settings")
        assertNotNull(parsed)
        assertEquals("com.android.settings", parsed?.packageName)
        assertFalse(parsed?.hasActivity == true)
        assertEquals("com.android.settings", parsed?.componentString)
    }

    @Test
    fun parsePackageAndShortActivity() {
        val parsed = LaunchTarget.parse("com.example.app/.MainActivity")
        assertNotNull(parsed)
        assertTrue(parsed?.hasActivity == true)
        assertEquals("com.example.app.MainActivity", parsed?.resolvedActivity)
        assertEquals("com.example.app/com.example.app.MainActivity", parsed?.componentString)
    }

    @Test
    fun parsePackageAndFullInnerActivity() {
        val parsed = LaunchTarget.parse("com.android.settings/com.android.settings.Settings\$WifiSettingsActivity")
        assertNotNull(parsed)
        assertEquals("com.android.settings.Settings\$WifiSettingsActivity", parsed?.resolvedActivity)
        assertEquals("Settings\$WifiSettingsActivity", LaunchTarget.shortDisplay("com.android.settings/com.android.settings.Settings\$WifiSettingsActivity"))
    }

    @Test
    fun rejectInvalidTargets() {
        assertNull(LaunchTarget.parse(""))
        assertNull(LaunchTarget.parse("com.example.app/"))
        assertNull(LaunchTarget.parse("com.example.app/a/b"))
        assertNull(LaunchTarget.parse("com.example.app;id"))
    }
}
