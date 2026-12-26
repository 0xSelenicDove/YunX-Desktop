package com.yunx.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

class DesktopActionsMacTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun findsTheAppBundleAroundTheLauncher() {
        assertEquals(File("/Applications/Y X.app").absoluteFile, DesktopActions.macAppBundle(File("/Applications/Y X.app/Contents/MacOS/Y X")))
        assertNull(DesktopActions.macAppBundle(File("/usr/bin/java")))
    }

    @Test
    fun restartWaitsForTheOldProcessThenOpensTheBundle() {
        assumeTrue(File("/bin/sh").canExecute())
        val out = File(tmp.root, "opened")
        val fakeOpen = File(tmp.root, "open").apply {
            writeText("#!/bin/sh\nprintf %s \"\$1\" > '${out.path}'\n"); setExecutable(true)
        }
        val bundle = File(tmp.root, "a \$(x) 'b'.app")
        val old = ProcessBuilder("/bin/sleep", "1").start()
        val command = DesktopActions.macRestartCommand(bundle, old.pid()).map { it.replace("/usr/bin/open", fakeOpen.path) }
        val restart = ProcessBuilder(command).start()
        Thread.sleep(400)
        assertEquals(false, out.exists())
        assertEquals(true, restart.waitFor(10, TimeUnit.SECONDS))
        assertEquals(bundle.absolutePath, out.readText())
    }

    @Test
    fun folderModeIsClearedEvenWhenTheDialogFails() {
        runCatching {
            DesktopActions.withDirectoryDialog {
                assertEquals("true", System.getProperty(DesktopActions.MAC_DIRECTORY_DIALOG))
                error("closed")
            }
        }
        assertNull(System.getProperty(DesktopActions.MAC_DIRECTORY_DIALOG))
    }
}
