package com.yunx.app.util

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLong
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import com.yunx.app.data.security.MacKeychain
import java.util.concurrent.Executors

/** 平台相关的「阻止系统空闲睡眠」；调用方保证 block / unblock 成对且在同一线程 */
internal interface SleepBlocker {
    fun block()
    fun unblock()
}

/**
 * 下载期间阻止系统空闲睡眠（屏幕仍可正常关闭）。
 *
 * [acquire] 可重复调用（每个任务开始时都会调一次），[release] 在全部任务结束时调一次即解除，
 * 因此这里记「是否已阻止」而不是引用计数 —— 计数在多任务并发时永远归不了零，电脑会一直无法睡眠。
 */
internal class KeepAwakeController(private val blocker: SleepBlocker) {
    /** Windows 的状态是线程本地属性，所有调用固定在此线程 */
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "yunx-keep-awake").apply { isDaemon = true }
    }

    /** 仅在 [executor] 线程访问 */
    private var blocking = false

    fun acquire() = set(true)

    fun release() = set(false)

    private fun set(block: Boolean) {
        executor.execute {
            if (blocking == block) return@execute
            runCatching { if (block) blocker.block() else blocker.unblock() }
                .onSuccess { blocking = block }
                .onFailure { Log.w("YunX-Awake", "${if (block) "阻止" else "恢复"}系统睡眠失败：${it.message}") }
        }
    }
}

object KeepAwake {
    private val controller = KeepAwakeController(if (MacKeychain.isMac) MacSleepBlocker() else WindowsSleepBlocker())

    fun acquire() = controller.acquire()

    fun release() = controller.release()
}

/** kernel32.SetThreadExecutionState(ES_CONTINUOUS | ES_SYSTEM_REQUIRED) */
private class WindowsSleepBlocker : SleepBlocker {
    private interface Kernel32 : StdCallLibrary {
        fun SetThreadExecutionState(esFlags: Int): Int
    }

    private val kernel32 by lazy { Native.load("kernel32", Kernel32::class.java) }

    override fun block() {
        kernel32.SetThreadExecutionState(ES_CONTINUOUS or ES_SYSTEM_REQUIRED)
    }

    override fun unblock() {
        kernel32.SetThreadExecutionState(ES_CONTINUOUS)
    }

    private companion object {
        const val ES_CONTINUOUS = 0x80000000.toInt()
        const val ES_SYSTEM_REQUIRED = 0x00000001
    }
}

/** IOKit 电源断言（与 `caffeinate -i` 相同）；进程退出或崩溃时由系统自动解除 */
internal class MacSleepBlocker : SleepBlocker {
    private interface IOKit : Library {
        fun IOPMAssertionCreateWithName(type: Pointer, level: Int, name: Pointer, id: IntByReference): Int
        fun IOPMAssertionRelease(id: Int): Int
    }

    private interface CoreFoundation : Library {
        fun CFStringCreateWithBytes(
            allocator: Pointer?, bytes: ByteArray, length: NativeLong, encoding: Int, external: Byte
        ): Pointer
        fun CFRelease(value: Pointer)
    }

    private val ioKit by lazy { Native.load("IOKit", IOKit::class.java) }
    private val cf by lazy { Native.load("CoreFoundation", CoreFoundation::class.java) }
    private var assertionId = 0

    override fun block() {
        val type = cfString("PreventUserIdleSystemSleep")
        val name = cfString(ASSERTION_NAME)
        try {
            val id = IntByReference()
            val result = ioKit.IOPMAssertionCreateWithName(type, LEVEL_ON, name, id)
            check(result == 0) { "IOPMAssertionCreateWithName 返回 $result" }
            assertionId = id.value
        } finally {
            cf.CFRelease(type)
            cf.CFRelease(name)
        }
    }

    override fun unblock() {
        val result = ioKit.IOPMAssertionRelease(assertionId)
        check(result == 0) { "IOPMAssertionRelease 返回 $result" }
    }

    private fun cfString(value: String): Pointer {
        val bytes = value.toByteArray(Charsets.UTF_8)
        return cf.CFStringCreateWithBytes(null, bytes, NativeLong(bytes.size.toLong()), UTF8, 0)
    }

    companion object {
        /** 显示在 `pmset -g assertions` 与「活动监视器」里 */
        internal const val ASSERTION_NAME = "YunX-Desktop is downloading"
        private const val LEVEL_ON = 255
        private const val UTF8 = 0x08000100
    }
}
