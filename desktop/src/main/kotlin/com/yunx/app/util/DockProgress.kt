package com.yunx.app.util

import com.yunx.app.data.security.MacKeychain
import java.awt.Taskbar
import java.util.concurrent.Executors

/**
 * macOS 下载进度：程序坞图标上的进度条 + 速度角标。
 *
 * macOS 的通知中心不支持进度条（Windows 的 toast 进度条没有对应物），程序坞图标是系统原生的位置。
 * 非 macOS 平台全部 no-op，Windows 见 [WindowsToastNotifier]。
 */
object DockProgress {
    private const val TAG = "YunX-Dock"
    private const val UPDATE_THROTTLE_MS = 1000L

    /** 超出 0..100 的值会让系统隐藏进度条 */
    private const val HIDDEN = -1

    /** 下载线程只投递、不等待：AWT / AppKit 卡住时绝不能连带卡住下载 */
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "yunx-dock-progress").apply { isDaemon = true }
    }

    /** 仅在 [executor] 线程访问 */
    private var iconPrepared = false

    private var active = false
    private var lastUpdateTs = 0L

    @Synchronized
    fun sessionStart() {
        active = true
    }

    /** @param speedText 为空则不显示角标 */
    @Synchronized
    fun update(done: Long, total: Long, speedText: String) {
        // 会话已结束后迟到的进度回调不能把进度条重新点亮
        if (!active) return
        val now = System.currentTimeMillis()
        if (now - lastUpdateTs < UPDATE_THROTTLE_MS) return
        lastUpdateTs = now
        show(percent(done, total), badge(speedText))
    }

    @Synchronized
    fun sessionEnd() {
        active = false
        lastUpdateTs = 0L
        show(HIDDEN, null)
    }

    internal fun percent(done: Long, total: Long): Int =
        if (total <= 0) 0 else (done.toDouble() / total * 100).toInt().coerceIn(0, 100)

    /** 角标很窄：`3.2 MB/s ↓` → `3.2MB` */
    internal fun badge(speedText: String): String? =
        speedText.substringBefore("/s").replace(" ", "").ifEmpty { null }

    private fun show(percent: Int, badge: String?) {
        if (!MacKeychain.isMac) return
        executor.execute {
            runCatching {
                val taskbar = Taskbar.getTaskbar()
                // JDK 的进度条依附于「自定义程序坞图标」视图：没设过图标时 setProgressValue
                // 不报错、也不显示任何东西，所以先把当前图标原样设回去
                if (!iconPrepared) {
                    taskbar.iconImage = taskbar.iconImage
                    iconPrepared = true
                }
                taskbar.setProgressValue(percent)
                taskbar.setIconBadge(badge)
            }.onFailure { Log.w(TAG, "更新程序坞进度失败：${it.message}") }
        }
    }
}
