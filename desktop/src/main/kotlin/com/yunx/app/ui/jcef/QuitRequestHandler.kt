package com.yunx.app.ui.jcef

import me.friwi.jcefmaven.MavenCefAppHandlerAdapter

/**
 * 接管 macOS 的退出请求（⌘Q / 应用菜单「退出」/ 程序坞「退出」）。
 *
 * CEF 在 macOS 上会拦下系统的 terminate 事件，默认只关闭 CEF 自己：应用留在原地，
 * 内嵌浏览器却已失效，登录页从此打不开。这里拒绝 CEF 的自行关闭，改由应用走正常退出流程
 * （退出钩子会落盘数据库并释放 CEF）。
 */
internal class QuitRequestHandler(private val onQuit: () -> Unit) : MavenCefAppHandlerAdapter() {

    /** @return true = 取消 CEF 的自行关闭 */
    override fun onBeforeTerminate(): Boolean {
        onQuit()
        return true
    }
}
