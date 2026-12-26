package com.yunx.app.ui.webkit

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.yunx.app.ui.browser.BrowserCookie
import kotlinx.coroutines.CompletableDeferred
import org.json.JSONArray
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** 页面脚本的执行结果：[url] 是执行时页面所在地址，[text] 为 null 表示没有结果或脚本出错 */
data class ScriptResult(val url: String?, val text: String?)

/**
 * macOS 系统 WebKit 的 JNA 桥，原生部分见 `desktop/macos/webkit/YunXWebView.m`。
 *
 * 原生函数立即返回，工作都在 AppKit 主线程完成，结果经回调送回，因此可以从任意线程调用。
 */
internal object WebKitBridge {

    private const val LIBRARY_NAME = "yunxwebview"

    @Suppress("FunctionName")
    private interface Api : Library {
        fun yx_open(page: Long, url: ByteArray, startScript: ByteArray?, hidden: Int)
        fun yx_place(page: Long, window: Pointer, x: Double, y: Double, width: Double, height: Double)
        fun yx_set_visible(page: Long, visible: Int)
        fun yx_reload(page: Long)
        fun yx_load(page: Long, url: ByteArray)
        fun yx_eval(page: Long, script: ByteArray, callback: EvalCallback, request: Long)
        fun yx_close(page: Long)
        fun yx_cookies(callback: TextCallback, request: Long)
        fun yx_clear_site_data(domains: ByteArray, callback: TextCallback, request: Long)
    }

    private fun interface EvalCallback : Callback {
        fun invoke(request: Long, url: Pointer?, result: Pointer?)
    }

    private fun interface TextCallback : Callback {
        fun invoke(request: Long, text: Pointer?)
    }

    private val api: Api by lazy { Native.load(LIBRARY_NAME, Api::class.java) }

    private val ids = AtomicLong(0)
    private val pendingScripts = ConcurrentHashMap<Long, CompletableDeferred<ScriptResult>>()
    private val pendingTexts = ConcurrentHashMap<Long, CompletableDeferred<String?>>()

    // 回调必须由字段持有：JNA 只保留弱引用，被回收后原生侧再回调就会崩溃
    private val onEval = EvalCallback { request, url, result ->
        pendingScripts.remove(request)?.complete(ScriptResult(url.utf8(), result.utf8()))
    }
    private val onText = TextCallback { request, text -> pendingTexts.remove(request)?.complete(text.utf8()) }

    /** 打开页面并返回编号；[hidden] 的页面不显示、不自动播放 */
    fun open(url: String, startScript: String? = null, hidden: Boolean = false): Long {
        val page = ids.incrementAndGet()
        api.yx_open(page, url.cString(), startScript?.cString(), if (hidden) 1 else 0)
        return page
    }

    /** 把页面放进窗口；坐标以窗口内容区左上角为原点，单位为点 */
    fun place(page: Long, windowHandle: Long, x: Double, y: Double, width: Double, height: Double) =
        api.yx_place(page, Pointer(windowHandle), x, y, width, height)

    fun setVisible(page: Long, visible: Boolean) = api.yx_set_visible(page, if (visible) 1 else 0)

    fun reload(page: Long) = api.yx_reload(page)

    fun load(page: Long, url: String) = api.yx_load(page, url.cString())

    fun close(page: Long) = api.yx_close(page)

    suspend fun evaluate(page: Long, script: String): ScriptResult =
        await(pendingScripts) { api.yx_eval(page, script.cString(), onEval, it) }

    suspend fun cookies(): List<BrowserCookie> =
        parseCookies(await(pendingTexts) { api.yx_cookies(onText, it) })

    /** 清除这些域名（含子域）的 Cookie 与网页存储 */
    suspend fun clearSiteData(domains: List<String>) {
        await(pendingTexts) { startClearing(domains, it) }
    }

    /** 同 [clearSiteData]，发出后立即返回 */
    fun clearSiteDataLater(domains: List<String>) = startClearing(domains, ids.incrementAndGet())

    private fun startClearing(domains: List<String>, request: Long) =
        api.yx_clear_site_data(domains.joinToString("\n").cString(), onText, request)

    private suspend fun <T> await(pending: MutableMap<Long, CompletableDeferred<T>>, start: (Long) -> Unit): T {
        val request = ids.incrementAndGet()
        val result = CompletableDeferred<T>()
        pending[request] = result
        try {
            start(request)
            return result.await()
        } finally {
            pending.remove(request)
        }
    }

    internal fun parseCookies(json: String?): List<BrowserCookie> {
        val list = JSONArray(json ?: return emptyList())
        return (0 until list.length()).map { index ->
            val cookie = list.getJSONObject(index)
            BrowserCookie(cookie.getString("name"), cookie.getString("value"), cookie.getString("domain"))
        }
    }

    // JNA 的 String 参数按系统默认编码转换，这里固定用 UTF-8
    private fun String.cString(): ByteArray = toByteArray(Charsets.UTF_8) + 0

    private fun Pointer?.utf8(): String? = this?.getString(0, "UTF-8")
}
