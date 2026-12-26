package com.yunx.app.ui.jcef

import com.yunx.app.ui.browser.BrowserCookie
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LoginCookieHeaderTest {

    private val cookies = listOf(
        BrowserCookie("BDUSS", "secret", ".baidu.com"),
        BrowserCookie("STOKEN", "old", "passport.baidu.com"),
        BrowserCookie("STOKEN", "new", "pan.baidu.com"),
        BrowserCookie("BDUSS", "other-site", ".example.com")
    )

    @Test
    fun `builds the header from the platform's own cookies once every required key is present`() {
        val header = loginCookieHeader(cookies, listOf("baidu.com"), requiredKeys = listOf("BDUSS", "STOKEN"))

        assertEquals("BDUSS=secret; STOKEN=new", header)
    }

    @Test
    fun `is not logged in while a required key is missing`() {
        assertNull(loginCookieHeader(cookies, listOf("baidu.com"), requiredKeys = listOf("BDUSS", "PTOKEN")))
    }

    @Test
    fun `one of the alternative keys is enough`() {
        val header = loginCookieHeader(
            listOf(BrowserCookie("authorization", "token", ".139.com")),
            listOf("139.com"),
            requiredKeys = listOf("Os_SSo_Sid"),
            anyOfKeys = listOf("Os_SSo_Sid", "authorization")
        )

        assertEquals("authorization=token", header)
    }

    @Test
    fun `is not logged in without any cookie`() {
        assertNull(loginCookieHeader(emptyList(), listOf("baidu.com"), listOf("BDUSS"), listOf("STOKEN")))
    }
}
