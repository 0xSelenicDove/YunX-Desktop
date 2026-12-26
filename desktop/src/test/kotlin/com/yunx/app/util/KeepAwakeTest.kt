package com.yunx.app.util

import com.yunx.app.data.security.MacKeychain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class KeepAwakeTest {
    private class RecordingBlocker : SleepBlocker {
        val calls = LinkedBlockingQueue<String>()
        override fun block() { calls.add("block") }
        override fun unblock() { calls.add("unblock") }
        fun next(): String? = calls.poll(2, TimeUnit.SECONDS)
    }

    @Test
    fun oneReleaseAllowsSleepAgainAfterSeveralDownloads() {
        val blocker = RecordingBlocker()
        val controller = KeepAwakeController(blocker)

        repeat(3) { controller.acquire() }
        controller.release()

        assertEquals("block", blocker.next())
        assertEquals("unblock", blocker.next())
        assertTrue(blocker.calls.isEmpty())
    }

    @Test
    fun releaseWithoutAcquireDoesNothingAndLaterAcquireStillWorks() {
        val blocker = RecordingBlocker()
        val controller = KeepAwakeController(blocker)

        controller.release()
        controller.acquire()

        assertEquals("block", blocker.next())
    }

    @Test
    fun macBlockerIsVisibleToTheSystemOnlyWhileHeld() {
        assumeTrue(MacKeychain.isMac)
        val blocker = MacSleepBlocker()

        blocker.block()
        val whileHeld = ownAssertion()
        blocker.unblock()

        assertTrue(whileHeld)
        assertFalse(ownAssertion())
    }

    private fun ownAssertion(): Boolean {
        val process = ProcessBuilder("/usr/bin/pmset", "-g", "assertions").redirectErrorStream(true).start()
        val pid = "pid ${ProcessHandle.current().pid()}("
        return process.inputStream.bufferedReader().readLines()
            .any { pid in it && "PreventUserIdleSystemSleep" in it && MacSleepBlocker.ASSERTION_NAME in it }
    }
}
