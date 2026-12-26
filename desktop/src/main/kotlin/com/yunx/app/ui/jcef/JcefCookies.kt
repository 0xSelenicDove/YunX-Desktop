package com.yunx.app.ui.jcef

import com.yunx.app.ui.browser.BrowserCookie
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import org.cef.callback.CefCookieVisitor
import org.cef.misc.BoolRef
import org.cef.network.CefCookie
import org.cef.network.CefCookieManager
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.resume

/**
 * JCEF 全局 Cookie 的读取与清除。
 *
 * ★ 线程约束：CEF 的 Cookie 回调由 AWT EDT 上的 timer 泵动（见 JcefHolder），
 *   **绝不能在 EDT 上阻塞等待回调**，否则回调永远不回来、界面还会卡住。
 */
internal object JcefCookies {

    /** visitAllCookies 是异步的，且没有「结束」回调：留出时间让 IO 线程写完（几百毫秒足够） */
    private const val VISIT_MS = 400L

    suspend fun all(): List<BrowserCookie> {
        val found = ConcurrentLinkedQueue<BrowserCookie>()
        CefCookieManager.getGlobalManager().visitAllCookies(object : CefCookieVisitor {
            override fun visit(cookie: CefCookie, count: Int, total: Int, delete: BoolRef): Boolean {
                found.add(BrowserCookie(cookie.name ?: "", cookie.value ?: "", cookie.domain ?: ""))
                return true
            }
        })
        delay(VISIT_MS)
        return found.toList()
    }

    suspend fun deleteAndWait(domains: List<String>) = suspendCancellableCoroutine { cont ->
        runCatching { delete(domains) { if (cont.isActive) cont.resume(Unit) } }
            .onFailure { if (cont.isActive) cont.resume(Unit) }
    }

    /** 遍历全部 cookie（命中即标记删除），完成后回调 [onFinished]（可能在 CEF IO 线程） */
    fun delete(domains: List<String>, onFinished: () -> Unit) {
        val manager = CefCookieManager.getGlobalManager() ?: run {
            onFinished()
            return
        }
        manager.visitAllCookies(object : CefCookieVisitor {
            override fun visit(cookie: CefCookie, count: Int, total: Int, delete: BoolRef): Boolean {
                val cookieDomain = (cookie.domain ?: "").removePrefix(".").lowercase()
                val hit = domains.any { d ->
                    val base = d.lowercase()
                    cookieDomain == base || cookieDomain.endsWith(".$base")
                }
                if (hit) {
                    // 设置 delete 出参为 true，CEF 会在遍历结束后删除该 cookie
                    runCatching { delete.set(true) }
                }
                // 最后一条（count+1==total）后 CEF 会以 count=total 再回调一次表示结束
                if (count + 1 >= total) onFinished()
                return true
            }
        })
        // 兜底：按 URL 批量删除，http/https 都覆盖，cookieName=null 表示该 URL 下全部
        domains.forEach { d ->
            runCatching { manager.deleteCookies("https://$d", null) }
            runCatching { manager.deleteCookies("http://$d", null) }
        }
    }
}
