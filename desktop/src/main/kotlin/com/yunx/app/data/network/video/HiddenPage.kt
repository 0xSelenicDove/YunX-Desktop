package com.yunx.app.data.network.video

import com.yunx.app.data.security.MacKeychain
import com.yunx.app.ui.webkit.WebKitPageReader

/** 在不显示的浏览器页面里取数：macOS 用系统 WebKit，其它系统用常驻的 JCEF（[HeadlessWebView]） */
internal object HiddenPage {

    /**
     * WebKit 能在页面运行前注入脚本；抖音会因此判定自己的请求签名无效，
     * 所以 macOS 上不改动页面，只读取它展示的数据（见 [DouyinPageState]）。
     */
    val readsUntouchedPage: Boolean get() = MacKeychain.isMac

    suspend fun loadAndExtract(
        url: String,
        userAgent: String,
        readyCheckJs: String,
        extractJs: String,
        timeoutMs: Long = 25_000L,
        pollIntervalMs: Long = 120L,
        extraDocumentStartJs: List<String> = emptyList(),
        isExpectedPage: (String) -> Boolean = { true }
    ): String? = if (MacKeychain.isMac) {
        WebKitPageReader.read(
            url, readyCheckJs, extractJs, timeoutMs, pollIntervalMs, extraDocumentStartJs, isExpectedPage
        )
    } else {
        HeadlessWebView.loadAndExtract(
            url, userAgent, readyCheckJs, extractJs, timeoutMs, pollIntervalMs, extraDocumentStartJs
        )
    }

    /** 提前热好隐藏浏览器；WebKit 冷启动只要几百毫秒，不需要 */
    fun prewarm(url: String) {
        if (!MacKeychain.isMac) HeadlessWebView.prewarm(url)
    }
}
