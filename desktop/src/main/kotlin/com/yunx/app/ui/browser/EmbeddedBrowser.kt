package com.yunx.app.ui.browser

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.graphics.Color
import com.yunx.app.data.security.MacKeychain
import com.yunx.app.ui.jcef.JcefBrowser
import com.yunx.app.ui.jcef.JcefCookies
import com.yunx.app.ui.jcef.JcefHolder
import com.yunx.app.ui.webkit.WebKitBridge
import com.yunx.app.ui.webkit.WebKitBrowser
import java.awt.BorderLayout
import java.awt.Component
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import javax.swing.JPanel
import javax.swing.SwingUtilities

data class BrowserCookie(val name: String, val value: String, val domain: String)

/** 登录页里的网页视图：macOS 用系统 WebKit，其它系统用 JCEF（内嵌 Chromium） */
interface EmbeddedBrowser {
    val component: Component

    /** 能否暂时从界面上移走而不丢失页面（JCEF 的画布一离开窗口，浏览器就销毁了） */
    val canLeaveWindow: Boolean get() = false

    suspend fun runScript(script: String)

    fun reload()

    fun close()
}

/**
 * 内嵌浏览器的统一入口。
 *
 * macOS 发布包不含 JCEF，因此所有引用 `org.cef` 的代码都放在 `ui/jcef` 的独立类里，只在其它系统上加载。
 */
object BrowserEngine {

    /** 可在 Compose 中观察：JCEF 后台初始化完成后翻转；WebKit 始终可用 */
    val isReady: Boolean get() = MacKeychain.isMac || JcefHolder.browserReady

    fun initInBackground() {
        if (!MacKeychain.isMac) JcefHolder.initInBackground()
    }

    /** 必须在 EDT 上调用；引擎未就绪时返回 null */
    fun open(url: String): EmbeddedBrowser? = if (MacKeychain.isMac) WebKitBrowser(url) else JcefBrowser.open(url)

    suspend fun cookies(): List<BrowserCookie> = if (MacKeychain.isMac) WebKitBridge.cookies() else JcefCookies.all()

    /** 清除这些域名的登录态，发出后立即返回 */
    fun clearLoginLater(domains: List<String>) {
        if (MacKeychain.isMac) WebKitBridge.clearSiteDataLater(domains) else JcefCookies.delete(domains) {}
    }

    /** 清除这些域名的登录态并等待完成 */
    suspend fun clearLogin(domains: List<String>) {
        if (MacKeychain.isMac) WebKitBridge.clearSiteData(domains) else JcefCookies.deleteAndWait(domains)
    }
}

/**
 * 把 [browser] 嵌进 Compose 布局，并让网页视图始终铺满所在区域。
 *
 * @param covered 应用正在网页所在位置显示弹窗：网页视图总在 Compose 内容之上，会挡住弹窗，所以先移走
 */
@Composable
fun EmbeddedBrowserView(browser: EmbeddedBrowser, covered: Boolean, modifier: Modifier = Modifier) {
    if (covered && browser.canLeaveWindow) return
    SwingPanel(
        factory = { FillingPanel(browser.component) },
        modifier = modifier,
        background = Color.White
    )
}

/**
 * Compose 侧尺寸变化时（窗口缩放 / 页面切换动画）BorderLayout 不一定立即重新布局浏览器画布，
 * 偶发「浏览器不铺满 / 留白」，所以每次布局后校正画布边界。
 */
private class FillingPanel(private val content: Component) : JPanel(BorderLayout()) {
    init {
        background = java.awt.Color.WHITE
        add(content, BorderLayout.CENTER)
        addComponentListener(object : ComponentAdapter() {
            override fun componentResized(e: ComponentEvent) = fill()
        })
        SwingUtilities.invokeLater { validate() }
    }

    override fun doLayout() {
        super.doLayout()
        fill()
    }

    private fun fill() {
        if (content.x != 0 || content.y != 0 || content.width != width || content.height != height) {
            content.setBounds(0, 0, width, height)
        }
    }
}
