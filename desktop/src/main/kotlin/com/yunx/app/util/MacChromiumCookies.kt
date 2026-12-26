package com.yunx.app.util

import java.io.File
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * macOS 上 Chromium 系浏览器的 Cookie：`v10` 前缀 + AES-128-CBC。
 *
 * 密钥由浏览器存在钥匙串里的口令派生；读取口令时系统会弹窗征求用户同意。
 */
internal object MacChromiumCookies {
    private const val TAG = "YunX-Cookie"
    private const val PREFIX = "v10"
    private const val SALT = "saltysalt"
    private const val ITERATIONS = 1003
    private const val KEY_BITS = 128
    private const val HOST_HASH_BYTES = 32
    private val IV = ByteArray(16) { ' '.code.toByte() }

    private class Browser(val name: String, val path: String, val keychainService: String)

    private val BROWSERS = listOf(
        Browser("Chrome", "Google/Chrome", "Chrome Safe Storage"),
        Browser("Edge", "Microsoft Edge", "Microsoft Edge Safe Storage"),
        Browser("Brave", "BraveSoftware/Brave-Browser", "Brave Safe Storage"),
        Browser("Vivaldi", "Vivaldi", "Vivaldi Safe Storage"),
        Browser("Opera", "com.operasoftware.Opera", "Opera Safe Storage")
    )

    fun discoverBrowsers(home: File): List<BrowserCookieImporter.BrowserInfo> {
        val support = File(home, "Library/Application Support")
        val chromium = BROWSERS.mapNotNull { browser ->
            val root = File(support, browser.path)
            // Opera 没有 Default 子目录，配置直接放在根目录
            val profiles = (listOf(root) + root.subDirs())
                .filter { BrowserCookieImporter.chromiumCookieFile(it) != null }
            if (profiles.isEmpty()) return@mapNotNull null
            BrowserCookieImporter.BrowserInfo(
                "chromium-${browser.name}", browser.name, BrowserCookieImporter.Kind.CHROMIUM,
                profiles, browser.keychainService
            )
        }
        val firefox = File(support, "Firefox/Profiles").subDirs().filter { File(it, "cookies.sqlite").isFile }
        if (firefox.isEmpty()) return chromium
        return chromium + BrowserCookieImporter.BrowserInfo(
            "firefox", "Firefox", BrowserCookieImporter.Kind.FIREFOX, firefox
        )
    }

    private fun File.subDirs(): List<File> = listFiles { f -> f.isDirectory }?.sortedBy { it.name }.orEmpty()

    /**
     * @param readPassword 从钥匙串读口令；只在真的遇到加密 Cookie 时调用，且最多一次（用户拒绝后不再追问）
     */
    fun decryptor(readPassword: () -> ByteArray): (String, ByteArray) -> String? {
        val key by lazy {
            runCatching { deriveKey(readPassword()) }
                .onFailure { Log.w(TAG, "未能读取浏览器的钥匙串口令：${it.message}") }
                .getOrNull()
        }
        return { host, bytes ->
            if (!bytes.startsWith(PREFIX)) null else key?.let { decrypt(it, host, bytes) }
        }
    }

    private fun ByteArray.startsWith(prefix: String) =
        size > prefix.length && prefix.indices.all { this[it] == prefix[it].code.toByte() }

    internal fun deriveKey(password: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(String(password, Charsets.UTF_8).toCharArray(), SALT.toByteArray(), ITERATIONS, KEY_BITS)
        return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded, "AES")
    }

    private fun decrypt(key: SecretKeySpec, host: String, bytes: ByteArray): String? = runCatching {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, key, IvParameterSpec(IV))
        val plain = cipher.doFinal(bytes, PREFIX.length, bytes.size - PREFIX.length)
        // 较新的版本会在明文前加上域名的 SHA-256
        val hostHash = MessageDigest.getInstance("SHA-256").digest(host.toByteArray())
        val hashed = plain.size >= HOST_HASH_BYTES && plain.copyOf(HOST_HASH_BYTES).contentEquals(hostHash)
        String(if (hashed) plain.copyOfRange(HOST_HASH_BYTES, plain.size) else plain, Charsets.UTF_8)
    }.getOrNull()
}
