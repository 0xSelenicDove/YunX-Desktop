package com.yunx.app.ui.login

import com.yunx.app.ui.browser.BrowserCookie
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class XunleiCredentialReaderTest {

    private fun cookie(name: String, value: String, domain: String = ".xunlei.com") = BrowserCookie(name, value, domain)

    @Test
    fun `joins the parts in order and decodes them`() {
        val credential = joinCredentialCookies(
            listOf(cookie("yunx_xl_cred_1", "a%22%3A1%7D"), cookie("yunx_xl_cred_n", "2"), cookie("yunx_xl_cred_0", "%7B%22"))
        )

        assertEquals("""{"a":1}""", credential)
    }

    @Test
    fun `waits while a part is missing`() {
        assertNull(joinCredentialCookies(listOf(cookie("yunx_xl_cred_n", "2"), cookie("yunx_xl_cred_0", "x"))))
    }

    @Test
    fun `ignores an impossible number of parts`() {
        listOf("0", "-1", "65", "abc").forEach { count ->
            assertNull(joinCredentialCookies(listOf(cookie("yunx_xl_cred_n", count), cookie("yunx_xl_cred_0", "x"))))
        }
    }

    @Test
    fun `ignores cookies of other sites`() {
        assertNull(
            joinCredentialCookies(
                listOf(cookie("yunx_xl_cred_n", "1", "example.com"), cookie("yunx_xl_cred_0", "x", "example.com"))
            )
        )
    }
}
