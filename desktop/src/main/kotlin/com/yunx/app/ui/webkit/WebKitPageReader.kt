package com.yunx.app.ui.webkit

import com.yunx.app.util.DiagnosticLog
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 用不显示的 WebKit 页面打开网址，等数据就绪后取回。
 *
 * 每次都用新页面，用完即关：Cookie 和缓存由系统保存，不需要常驻，也就没有空闲时的开销。
 */
internal object WebKitPageReader {

    /** 网站把页面带到别处时，重新打开原网址的次数上限 */
    private const val MAX_REOPENS = 2

    suspend fun read(
        url: String,
        readyCheckJs: String,
        extractJs: String,
        timeoutMs: Long,
        pollIntervalMs: Long,
        startScripts: List<String>,
        isExpectedPage: (String) -> Boolean
    ): String? {
        val page = WebKitBridge.open(url, startScripts.joinToString("\n").ifEmpty { null }, hidden = true)
        val startedAt = System.currentTimeMillis()
        return try {
            val text = withTimeoutOrNull(timeoutMs) {
                waitUntilReady(page, url, readyCheckJs, pollIntervalMs, isExpectedPage)
                WebKitBridge.evaluate(page, asText(extractJs)).text
            }
            val elapsed = System.currentTimeMillis() - startedAt
            if (text == null) {
                DiagnosticLog.warn(DiagnosticLog.NETWORK, "webkit_page_no_result", "url=$url elapsedMs=$elapsed")
            } else {
                DiagnosticLog.event(DiagnosticLog.NETWORK, "webkit_page_ok", "url=$url elapsedMs=$elapsed bytes=${text.length}")
            }
            text
        } finally {
            WebKitBridge.close(page)
        }
    }

    private suspend fun waitUntilReady(
        page: Long,
        url: String,
        readyCheckJs: String,
        pollIntervalMs: Long,
        isExpectedPage: (String) -> Boolean
    ) {
        val probe = asText(readyCheckJs)
        var reopens = 0
        while (true) {
            val state = WebKitBridge.evaluate(page, probe)
            val address = state.url
            if (address != null && !isExpectedPage(address)) {
                if (reopens < MAX_REOPENS) {
                    reopens++
                    DiagnosticLog.warn(DiagnosticLog.NETWORK, "webkit_page_reopen", "url=$url movedTo=$address count=$reopens")
                    WebKitBridge.load(page, url)
                    delay(REOPEN_SETTLE_MS)
                }
            } else if (state.text == "true") {
                return
            }
            delay(pollIntervalMs)
        }
    }

    /** 重新打开后，页面地址更新前的等待时间 */
    private const val REOPEN_SETTLE_MS = 500L

    /** 结果统一成文本：字符串原样返回，其它值转成 JSON */
    internal fun asText(js: String): String =
        "(function(){var r=(\n$js\n);return typeof r==='string'?r:JSON.stringify(r)})()"
}
