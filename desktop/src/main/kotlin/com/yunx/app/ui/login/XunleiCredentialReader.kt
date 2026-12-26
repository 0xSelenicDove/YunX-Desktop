package com.yunx.app.ui.login

import com.yunx.app.data.network.XunleiWebCredential
import com.yunx.app.ui.browser.BrowserCookie
import com.yunx.app.ui.browser.BrowserEngine
import com.yunx.app.ui.browser.EmbeddedBrowser
import com.yunx.app.ui.jcef.JcefBrowser
import com.yunx.app.ui.webkit.WebKitBrowser
import kotlinx.coroutines.delay
import java.net.URLDecoder

/** 注入脚本后给页面写 Cookie 一点时间，再读回 */
private const val COOKIE_SETTLE_MS = 400L

/** Cookie 桥的分片数上限，超过说明不是本应用写入的 */
private const val MAX_CREDENTIAL_PARTS = 64

/**
 * 读取迅雷网页登录页保存在 localStorage 里的凭据；还没登录时返回 null。
 * 只认可信域名（*.xunlei.com / https），避免页面被跳到别的站点时误读。
 *
 * WebKit 能直接拿到脚本返回值；JCEF 拿不到，所以走「Cookie 桥」：
 * 脚本把凭据分片写进 `yunx_xl_cred_*` Cookie，再从 Cookie 库读回。
 */
internal suspend fun readXunleiCredential(browser: EmbeddedBrowser): String? {
    if (browser is WebKitBrowser) {
        val result = browser.evaluate(XunleiWebCredential.READ_SCRIPT)
        if (!XunleiWebCredential.isTrustedUrl(result.url)) return null
        return result.text?.takeIf { it.isNotBlank() }?.let(::urlDecoded)
    }
    browser.runScript(XunleiWebCredential.COOKIE_BRIDGE_SCRIPT)
    delay(COOKIE_SETTLE_MS)
    if (!XunleiWebCredential.isTrustedUrl((browser as? JcefBrowser)?.currentUrl)) return null
    return joinCredentialCookies(BrowserEngine.cookies())
}

/** 把 `yunx_xl_cred_*` 分片拼回完整凭据；页面尚未写入 / 分片不完整时返回 null */
internal fun joinCredentialCookies(cookies: List<BrowserCookie>): String? {
    val values = cookies.filter { it.domain.contains("xunlei.com") }.associate { it.name to it.value }
    val count = values[XunleiWebCredential.CRED_COOKIE_COUNT]?.trim()?.toIntOrNull() ?: return null
    if (count !in 1..MAX_CREDENTIAL_PARTS) return null
    val parts = (0 until count).map { values["${XunleiWebCredential.CRED_COOKIE_PREFIX}$it"] ?: return null }
    return urlDecoded(parts.joinToString(""))
}

private fun urlDecoded(text: String): String? = runCatching { URLDecoder.decode(text, "UTF-8") }.getOrNull()
