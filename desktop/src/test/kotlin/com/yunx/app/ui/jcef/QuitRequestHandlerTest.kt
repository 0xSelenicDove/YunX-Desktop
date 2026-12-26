package com.yunx.app.ui.jcef

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** macOS 的 ⌘Q：由应用自己退出，不能让 CEF 只关掉内嵌浏览器、把应用留在原地 */
class QuitRequestHandlerTest {

    @Test
    fun quitIsHandedToTheAppInsteadOfStoppingOnlyTheBrowser() {
        var quitRequests = 0
        val handler = QuitRequestHandler { quitRequests++ }

        val cancelsBrowserShutdown = handler.onBeforeTerminate()

        assertTrue("返回 false 会让 CEF 立刻自行关闭", cancelsBrowserShutdown)
        assertEquals(1, quitRequests)
    }
}
