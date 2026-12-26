package com.yunx.app.ui.webkit

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/** macOS 应用包里没有 JCEF：启动、登录和取数用到的类都不能依赖 `org.cef` */
class MacRuntimeTest {

    @Before
    fun onlyOnMac() = assumeTrue(System.getProperty("os.name").startsWith("Mac"))

    @Test
    fun `Chromium is not shipped`() {
        assertThrows(ClassNotFoundException::class.java) { Class.forName("org.cef.CefApp") }
    }

    @Test
    fun `classes used on a Mac load without Chromium`() {
        listOf(
            "com.yunx.app.MainKt",
            "com.yunx.app.ui.MainScreenKt",
            "com.yunx.app.ui.QuitRequest",
            "com.yunx.app.ui.browser.BrowserEngine",
            "com.yunx.app.ui.browser.EmbeddedBrowserKt",
            "com.yunx.app.ui.jcef.JcefLoginPaneKt",
            "com.yunx.app.ui.login.CookieLoginContentKt",
            "com.yunx.app.ui.login.XunleiWebLoginScreenKt",
            "com.yunx.app.ui.login.XunleiCredentialReaderKt",
            "com.yunx.app.ui.webkit.WebKitBrowser",
            "com.yunx.app.data.network.video.HiddenPage",
            "com.yunx.app.data.network.video.DouyinParser",
            "com.yunx.app.util.CookieCleaner"
        ).forEach { Class.forName(it) }
    }

    @Test
    fun `the WebKit library is bundled for this Mac`() {
        val folder = if (System.getProperty("os.arch") == "aarch64") "darwin-aarch64" else "darwin-x86-64"

        assertNotNull(javaClass.getResource("/$folder/libyunxwebview.dylib"))
    }
}
