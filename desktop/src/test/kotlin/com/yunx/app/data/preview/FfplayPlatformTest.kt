package com.yunx.app.data.preview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FfplayPlatformTest {
    @Test
    fun onlyWindowsExecutablesHaveAnExtension() {
        assertEquals("ffprobe.exe", FfplayManager.executableName("ffprobe", windows = true))
        assertEquals("ffprobe", FfplayManager.executableName("ffprobe", windows = false))
    }

    @Test
    fun searchesHomebrewBecauseFinderAppsLackTheShellPath() {
        assertTrue(FfplayManager.UNIX_DIRS.any { it.path == "/opt/homebrew/bin" })
        assertTrue(FfplayManager.UNIX_DIRS.any { it.path == "/usr/local/bin" })
    }
}
