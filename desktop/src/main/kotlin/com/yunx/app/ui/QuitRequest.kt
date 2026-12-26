package com.yunx.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.awt.Desktop

/** macOS 的退出请求（⌘Q / 应用菜单 / 程序坞 / 菜单栏图标），由 MainScreen 走正常退出流程 */
object QuitRequest {

    /** 可在 Compose 中观察 */
    var isPending by mutableStateOf(false)
        private set

    fun request() {
        isPending = true
    }

    fun onHandled() {
        isPending = false
    }

    /** 接管系统的退出事件：下载未完成时需要先确认，不能让 AWT 直接结束进程 */
    fun installSystemHandler() {
        Desktop.getDesktop().setQuitHandler { _, response ->
            response.cancelQuit()
            request()
        }
    }
}
