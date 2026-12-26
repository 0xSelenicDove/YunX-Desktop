package com.yunx.app.util

import com.sun.jna.platform.win32.Crypt32Util
import com.yunx.app.AppContext
import com.yunx.app.data.security.MacKeychain
import java.io.File
import java.sql.DriverManager

/**
 * 一键从本机浏览器导入网盘登录 Cookie（方案 A）。
 *
 * - Chromium 系（Chrome / Edge / 360 / QQ / 搜狗 / Opera / Brave 等）：
 *   Network\Cookies（SQLite）中的 encrypted_value 为 "v10" 前缀 + Windows DPAPI 加密载荷，
 *   用 CryptUnprotectData 解密（同一 Windows 用户下可解）。
 *   "v20" 前缀为「应用绑定加密」（Chrome 127+ / 较新 Edge），本应用无法解密 → 跳过该 Cookie。
 *   macOS 的加密方式不同，见 [MacChromiumCookies]。
 * - Firefox：cookies.sqlite 中 value 为明文，直接读取。
 */
object BrowserCookieImporter {

    private const val TAG = "YunX-Cookie"
    private const val COPY_PREFIX = "browser-cookies-"
    private val DB_SUFFIXES = listOf("", "-wal", "-shm")

    enum class Kind { CHROMIUM, FIREFOX }

    data class BrowserInfo(
        val id: String,
        val displayName: String,
        val kind: Kind,
        val profileDirs: List<File>,
        /** macOS：该浏览器在钥匙串里保存 Cookie 密钥的条目名 */
        val keychainService: String? = null
    )

    data class FoundCookies(
        val browserName: String,
        val cookie: String,
        val count: Int
    )

    /** 平台 → 需要匹配的 Cookie 域名后缀 */
    fun domainSuffixes(platform: String): List<String> = when (platform) {
        "QUARK" -> listOf(".quark.cn")
        "UC" -> listOf(".uc.cn")
        "BAIDU" -> listOf(".baidu.com")
        "C139" -> listOf("mail.10086.cn", "yun.139.com", ".10086.cn")
        "PAN115" -> listOf(".115.com", ".115cdn.com")
        else -> emptyList()
    }

    /** 发现本机已安装浏览器的 Cookie 库目录（存在 cookies 文件才算） */
    fun discoverBrowsers(): List<BrowserInfo> {
        if (MacKeychain.isMac) return MacChromiumCookies.discoverBrowsers(File(System.getProperty("user.home")))
        val local = System.getenv("LOCALAPPDATA")?.let { File(it) } ?: return emptyList()
        val roaming = System.getenv("APPDATA")?.let { File(it) } ?: return emptyList()
        val out = mutableListOf<BrowserInfo>()

        // Chromium 系：<root>/Network/Cookies
        val chromiumCandidates = listOf(
            "Chrome" to listOf(File(local, "Google\\Chrome\\User Data")),
            "Edge" to listOf(File(local, "Microsoft\\Edge\\User Data")),
            "360极速浏览器" to listOf(File(local, "360Chrome\\Chrome\\User Data")),
            "360安全浏览器" to listOf(
                File(roaming, "360se6\\User Data"),
                File(roaming, "360se\\User Data"),
                File(local, "360se6\\User Data")
            ),
            "QQ浏览器" to listOf(File(local, "Tencent\\QQBrowser\\User Data")),
            "搜狗浏览器" to listOf(
                File(roaming, "SogouExplorer\\User Data"),
                File(local, "SogouExplorer\\User Data")
            ),
            "Opera" to listOf(File(roaming, "Opera Software\\Opera Stable")),
            "Brave" to listOf(File(local, "BraveSoftware\\Brave-Browser\\User Data")),
            "Vivaldi" to listOf(File(local, "Vivaldi\\User Data"))
        )
        for ((name, roots) in chromiumCandidates) {
            val existing = roots.filter { root ->
                root.isDirectory && File(root, "Network\\Cookies").exists()
            }
            if (existing.isNotEmpty()) {
                out += BrowserInfo("chromium-$name", name, Kind.CHROMIUM, existing)
            }
        }

        // Firefox：<Profiles>/xxx/cookies.sqlite
        val ffRoot = File(roaming, "Mozilla\\Firefox\\Profiles")
        if (ffRoot.isDirectory) {
            val profiles = ffRoot.listFiles { f -> f.isDirectory && File(f, "cookies.sqlite").exists() }
                ?.toList() ?: emptyList()
            if (profiles.isNotEmpty()) {
                out += BrowserInfo("firefox", "Firefox", Kind.FIREFOX, profiles)
            }
        }
        return out
    }

    /** 从指定浏览器导入指定平台的 Cookie；每个有匹配 Cookie 的用户配置各返回一项，由用户挑选 */
    fun importFrom(browser: BrowserInfo, domains: List<String>): List<FoundCookies> =
        when (browser.kind) {
            Kind.CHROMIUM -> importChromium(browser, domains, chromiumDecryptor(browser))
            Kind.FIREFOX -> importFirefox(browser, domains)
        }

    // ---------- Chromium ----------

    private fun chromiumDecryptor(browser: BrowserInfo): (String, ByteArray) -> String? =
        browser.keychainService
            ?.let { MacChromiumCookies.decryptor { MacKeychain.readForeignPassword(it) } }
            ?: { _, bytes -> decryptChromiumValue(bytes) }

    internal fun importChromium(
        browser: BrowserInfo, domains: List<String>, decrypt: (String, ByteArray) -> String?
    ): List<FoundCookies> = browser.profileDirs.mapNotNull { profile ->
        val source = chromiumCookieFile(profile) ?: return@mapNotNull null
        readCopy(browser, profile, source) { extractChromium(it, domains, decrypt) }
    }

    /** 浏览器运行时会占用原文件，所以读取副本；副本含敏感数据，用完即删 */
    private fun readCopy(
        browser: BrowserInfo, profile: File, source: File, extract: (File) -> String?
    ): FoundCookies? {
        val copy = File(AppContext.cacheDir, "$COPY_PREFIX${System.nanoTime()}.db")
        val copies = DB_SUFFIXES.map { File(copy.path + it) }
        // 等待钥匙串授权时用户可能直接退出应用，此时 finally 不会执行
        copies.forEach { it.deleteOnExit() }
        return try {
            source.copyTo(copy, overwrite = true)
            // 浏览器运行时，最近的登录可能还在 WAL 里
            File("${source.path}-wal").takeIf { it.isFile }?.copyTo(File("${copy.path}-wal"), overwrite = true)
            val cookie = extract(copy) ?: return null
            val name = if (browser.profileDirs.size > 1) "${browser.displayName}（${profile.name}）" else browser.displayName
            FoundCookies(name, cookie, cookie.split(';').size)
        } catch (e: Exception) {
            Log.w(TAG, "读取 ${browser.displayName} Cookie 失败: ${e.message}")
            null
        } finally {
            copies.forEach { it.delete() }
        }
    }

    /** 清掉上次被强制结束时残留的副本（应用启动时调用） */
    fun deleteStaleCopies(dir: File) {
        dir.listFiles { f -> f.isFile && f.name.startsWith(COPY_PREFIX) }?.forEach { it.delete() }
    }

    /** 新版在 Network 子目录，旧版直接在配置目录 */
    internal fun chromiumCookieFile(profile: File): File? =
        listOf(File(profile, "Network/Cookies"), File(profile, "Cookies")).firstOrNull { it.isFile }

    internal fun extractChromium(
        dbFile: File, domains: List<String>, decrypt: (String, ByteArray) -> String?
    ): String? {
        Class.forName("org.sqlite.JDBC")
        DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
            val likeClause = domains.joinToString(" OR ") { "host_key LIKE ?" }
            conn.prepareStatement(
                "SELECT host_key, name, encrypted_value FROM cookies WHERE $likeClause"
            ).use { st ->
                domains.forEachIndexed { i, d -> st.setString(i + 1, "%$d%") }
                st.executeQuery().use { rs ->
                    val pairs = mutableListOf<String>()
                    while (rs.next()) {
                        val name = rs.getString(2)
                        val value = decrypt(rs.getString(1), rs.getBytes(3) ?: continue) ?: continue
                        if (name.isNotBlank()) pairs += "$name=$value"
                    }
                    if (pairs.isEmpty()) return null
                    return pairs.joinToString("; ")
                }
            }
        }
    }

    /**
     * Chromium encrypted_value：
     * - "v10" 前缀 + DPAPI 载荷 → CryptUnprotectData 解密；
     * - "v20" 前缀（应用绑定加密，Chrome 127+）→ 返回 null（无法解密，跳过后整体提示）；
     * - 无前缀（个别旧版）→ 直接按 DPAPI 尝试。
     */
    private fun decryptChromiumValue(bytes: ByteArray): String? {
        if (bytes.size < 3) return null
        var offset = 0
        if (bytes[0] == 'v'.code.toByte() &&
            bytes[1] in '0'.code.toByte()..'9'.code.toByte() &&
            bytes[2] in '0'.code.toByte()..'9'.code.toByte()
        ) {
            // v10 / v20 等版本前缀
            val version = (bytes[1] - '0'.code.toByte()) * 10 + (bytes[2] - '0'.code.toByte())
            if (version >= 20) return null // 应用绑定加密，无法解密
            offset = 3
        }
        val payload = if (offset > 0) bytes.copyOfRange(offset, bytes.size) else bytes
        return runCatching {
            val plain = Crypt32Util.cryptUnprotectData(payload)
            String(plain, Charsets.UTF_8)
        }.getOrNull()
    }

    // ---------- Firefox ----------

    internal fun importFirefox(browser: BrowserInfo, domains: List<String>): List<FoundCookies> =
        browser.profileDirs.mapNotNull { profile ->
            val source = File(profile, "cookies.sqlite").takeIf { it.isFile } ?: return@mapNotNull null
            readCopy(browser, profile, source) { extractFirefox(it, domains) }
        }

    private fun extractFirefox(dbFile: File, domains: List<String>): String? {
        Class.forName("org.sqlite.JDBC")
        DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
            val likeClause = domains.joinToString(" OR ") { "host LIKE ?" }
            conn.prepareStatement(
                "SELECT host, name, value FROM moz_cookies WHERE $likeClause"
            ).use { st ->
                domains.forEachIndexed { i, d -> st.setString(i + 1, "%$d%") }
                st.executeQuery().use { rs ->
                    val pairs = mutableListOf<String>()
                    while (rs.next()) {
                        val name = rs.getString(2)
                        val value = rs.getString(3)
                        if (name.isNotBlank()) pairs += "$name=$value"
                    }
                    if (pairs.isEmpty()) return null
                    return pairs.joinToString("; ")
                }
            }
        }
    }
}
