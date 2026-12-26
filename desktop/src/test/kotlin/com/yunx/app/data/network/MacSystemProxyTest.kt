package com.yunx.app.data.network

import com.yunx.app.data.network.SystemProxy.Inspect
import org.junit.Assert.assertEquals
import org.junit.Test

/** `scutil --proxy` 输出的解析 */
class MacSystemProxyTest {
    private fun dict(vararg lines: String) =
        "<dictionary> {\n  ExceptionsList : <array> {\n    0 : 127.0.0.1\n  }\n" + lines.joinToString("") { "  $it\n" } + "}"

    @Test
    fun enabledHttpProxyIsUsed() = assertEquals(
        Inspect.Proxy("127.0.0.1", 7897),
        SystemProxy.parseMac(dict("HTTPEnable : 1", "HTTPPort : 7897", "HTTPProxy : 127.0.0.1", "HTTPSEnable : 0"))
    )

    @Test
    fun httpsOnlyAndIpv6AreSupported() = assertEquals(
        Inspect.Proxy("::1", 8080),
        SystemProxy.parseMac(dict("HTTPEnable : 0", "HTTPSEnable : 1", "HTTPSPort : 8080", "HTTPSProxy : ::1"))
    )

    @Test
    fun disabledProxyIsDirectEvenIfAddressRemains() = assertEquals(
        Inspect.Direct,
        SystemProxy.parseMac(dict("HTTPEnable : 0", "HTTPPort : 7897", "HTTPProxy : 127.0.0.1"))
    )

    @Test
    fun socksOnlyIsDirect() = assertEquals(
        Inspect.Direct,
        SystemProxy.parseMac(dict("SOCKSEnable : 1", "SOCKSPort : 7897", "SOCKSProxy : 127.0.0.1"))
    )

    @Test
    fun pacIsReportedAsUnsupported() = assertEquals(
        Inspect.PacUnsupported,
        SystemProxy.parseMac(dict("ProxyAutoConfigEnable : 1", "ProxyAutoConfigURLString : http://localhost/p.pac"))
    )
}
