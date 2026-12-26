package com.yunx.app.ui.webkit

import com.yunx.app.ui.browser.BrowserCookie
import org.junit.Assert.assertEquals
import org.junit.Test

class WebKitBridgeTest {

    @Test
    fun `reads the cookie list sent by the native side`() {
        val cookies = WebKitBridge.parseCookies(
            """[{"name":"BDUSS","value":"a=b\"c","domain":".baidu.com"},{"name":"昵称","value":"","domain":"115.com"}]"""
        )

        assertEquals(
            listOf(BrowserCookie("BDUSS", "a=b\"c", ".baidu.com"), BrowserCookie("昵称", "", "115.com")),
            cookies
        )
    }

    @Test
    fun `no answer means no cookies`() {
        assertEquals(emptyList<BrowserCookie>(), WebKitBridge.parseCookies(null))
    }

    @Test
    fun `script results are always turned into text`() {
        val script = WebKitPageReader.asText("(function(){return {a:1}})() // note")

        assertEquals(
            "(function(){var r=(\n(function(){return {a:1}})() // note\n);" +
                "return typeof r==='string'?r:JSON.stringify(r)})()",
            script
        )
    }
}
