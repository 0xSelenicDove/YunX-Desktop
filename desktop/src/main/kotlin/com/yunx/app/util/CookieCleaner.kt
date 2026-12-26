package com.yunx.app.util

import com.yunx.app.ui.browser.BrowserEngine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 退出登录时清除内嵌浏览器中指定网盘域名的登录态。
 *
 * 所有 AccountRepository.logout 都会调用本工具，避免再次登录时被
 * 内嵌浏览器已保留的会话自动登录。JCEF 未初始化（用户从未打开过登录页）时静默忽略。
 *
 * 引擎的回调不能在 EDT 上阻塞等待（见 [BrowserEngine]），所以提供两种用法：
 *   - [clearCookiesForDomains]：发出去就返回（退出登录等无需等待的场景）；
 *   - [clearCookiesAndWait]：挂起等待完成（「添加账号」前必须先清干净旧登录态，
 *     否则网页登录页会直接把老账号再登回来）。
 */
object CookieCleaner {

    private const val TAG = "YunX-CookieCleaner"

    /**
     * 清除给定域名列表下的所有 Cookie（**不等待**完成）。
     * @param domains 域名片段列表，如 ["pan.baidu.com", "baidu.com"]；
     *                cookie 的 domain 命中任一（忽略前导点、忽略大小写）即清除。
     */
    fun clearCookiesForDomains(domains: List<String>) {
        if (domains.isEmpty()) return
        runCatching { BrowserEngine.clearLoginLater(domains) }
            .onFailure { Log.w(TAG, "清除网页登录态失败：$it") }
    }

    /**
     * 清除并**等待**删除完成（最多 [timeoutMs]）；供「添加账号」这类必须先清干净的场景使用。
     * 调用方在协程里调用即可，不会阻塞 EDT。
     */
    suspend fun clearCookiesAndWait(domains: List<String>, timeoutMs: Long = 1500L) {
        if (domains.isEmpty()) return
        withTimeoutOrNull(timeoutMs) { BrowserEngine.clearLogin(domains) }
    }
}
