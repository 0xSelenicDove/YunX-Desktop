package com.yunx.app.ui.jcef

import com.yunx.app.ui.browser.EmbeddedBrowser
import org.cef.CefClient
import org.cef.browser.CefBrowser
import java.awt.Component
import javax.swing.SwingUtilities

/** JCEF（内嵌 Chromium）网页视图 */
class JcefBrowser private constructor(
    private val client: CefClient,
    private val browser: CefBrowser,
    private val url: String
) : EmbeddedBrowser {

    override val component: Component get() = browser.uiComponent

    val currentUrl: String? get() = runCatching { browser.url }.getOrNull()

    override suspend fun runScript(script: String) {
        SwingUtilities.invokeLater { runCatching { browser.executeJavaScript(script, url, 0) } }
    }

    override fun reload() {
        SwingUtilities.invokeLater { runCatching { browser.reload() } }
    }

    override fun close() {
        runCatching { browser.close(true) }
        runCatching { client.dispose() }
    }

    companion object {
        fun open(url: String): JcefBrowser? {
            val client = (JcefHolder.app() ?: return null).createClient()
            // 不调用 createImmediately()：它会在画布尚未挂到窗口（尺寸为 0）时
            // 强行创建原生浏览器窗口，首次绘制丢失 → 白屏直到手动缩放窗口。
            // 交给 java-cef 在画布 addNotify（拿到真实尺寸）时自动创建，
            // 登录页一显示画布即挂载，页面加载与 Cookie 检测仅延迟几毫秒。
            return JcefBrowser(client, client.createBrowser(url, false, false), url)
        }
    }
}
