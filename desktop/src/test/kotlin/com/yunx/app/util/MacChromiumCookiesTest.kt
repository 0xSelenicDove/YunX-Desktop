package com.yunx.app.util

import com.yunx.app.AppContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest
import java.sql.DriverManager
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec

/** 只用临时目录里的假数据库和假口令，绝不读取本机浏览器或钥匙串。 */
class MacChromiumCookiesTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val password = "fake-password".toByteArray()
    private val host = ".example.com"

    private fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.ENCRYPT_MODE, MacChromiumCookies.deriveKey(password),
            IvParameterSpec(ByteArray(16) { 0x20 })
        )
        return "v10".toByteArray() + cipher.doFinal(plain)
    }

    private fun hostHash() = MessageDigest.getInstance("SHA-256").digest(host.toByteArray())

    private fun touch(path: String) = File(tmp.root, path).apply { parentFile.mkdirs(); writeText("") }

    @Test
    fun derivesTheSameKeyAsChromium() {
        // openssl kdf -keylen 16 -kdfopt digest:SHA1 -kdfopt pass:peanuts -kdfopt salt:saltysalt -kdfopt iter:1003 PBKDF2
        val hex = MacChromiumCookies.deriveKey("peanuts".toByteArray()).encoded.joinToString("") { "%02x".format(it) }
        assertEquals("d9a09d499b4e1b7461f28e67972c6dbd", hex)
    }

    @Test
    fun decryptsValuesWithAndWithoutHostHash() {
        val decrypt = MacChromiumCookies.decryptor { password }
        assertEquals("abc", decrypt(host, encrypt("abc".toByteArray())))
        assertEquals("abc", decrypt(host, encrypt(hostHash() + "abc".toByteArray())))
    }

    @Test
    fun asksForThePasswordOnlyWhenNeededAndOnlyOnceAfterRefusal() {
        var asked = 0
        val decrypt = MacChromiumCookies.decryptor { asked++; error("denied") }
        assertNull(decrypt(host, "plain".toByteArray()))
        assertEquals(0, asked)
        assertNull(decrypt(host, encrypt("a".toByteArray())))
        assertNull(decrypt(host, encrypt("b".toByteArray())))
        assertEquals(1, asked)
    }

    @Test
    fun wrongPasswordNeverReturnsTheValue() {
        val value = MacChromiumCookies.decryptor { "other".toByteArray() }(host, encrypt("abc".toByteArray()))
        assert(value != "abc")
    }

    private fun chromiumProfile(name: String, value: String): File {
        val profile = File(tmp.root, name).apply { mkdirs() }
        sql(File(profile, "Cookies"), "CREATE TABLE cookies(host_key TEXT, name TEXT, encrypted_value BLOB)")
        DriverManager.getConnection("jdbc:sqlite:${File(profile, "Cookies").path}").use { c ->
            c.prepareStatement("INSERT INTO cookies VALUES(?,?,?)").use { st ->
                listOf(host to "sid", ".other.org" to "nope").forEach { (h, n) ->
                    st.setString(1, h); st.setString(2, n); st.setBytes(3, encrypt(value.toByteArray())); st.executeUpdate()
                }
            }
        }
        return profile
    }

    private fun sql(db: File, vararg statements: String) {
        Class.forName("org.sqlite.JDBC")
        DriverManager.getConnection("jdbc:sqlite:${db.path}").use { c ->
            c.createStatement().use { st -> statements.forEach { st.execute(it) } }
        }
    }

    private fun leftovers() =
        AppContext.cacheDir.listFiles { f -> f.name.startsWith("browser-cookies-") }.orEmpty().toList()

    @Test
    fun offersEveryChromiumProfileAndLeavesNoCopies() {
        AppContext.cacheDir.mkdirs()
        val browser = BrowserCookieImporter.BrowserInfo(
            "c", "Chrome", BrowserCookieImporter.Kind.CHROMIUM,
            listOf(chromiumProfile("Default", "v1"), chromiumProfile("Profile 1", "v2"))
        )
        val found = BrowserCookieImporter.importChromium(
            browser, listOf("example.com"), MacChromiumCookies.decryptor { password }
        )
        assertEquals(listOf("Chrome（Default）" to "sid=v1", "Chrome（Profile 1）" to "sid=v2"), found.map { it.browserName to it.cookie })
        assertEquals(emptyList<File>(), leftovers())
    }

    @Test
    fun readsFirefoxProfile() {
        AppContext.cacheDir.mkdirs()
        val profile = File(tmp.root, "ff").apply { mkdirs() }
        sql(
            File(profile, "cookies.sqlite"), "CREATE TABLE moz_cookies(host TEXT, name TEXT, value TEXT)",
            "INSERT INTO moz_cookies VALUES('.example.com','sid','f1'),('.other.org','nope','x')"
        )
        val browser = BrowserCookieImporter.BrowserInfo("f", "Firefox", BrowserCookieImporter.Kind.FIREFOX, listOf(profile))
        assertEquals(
            listOf("Firefox" to "sid=f1"),
            BrowserCookieImporter.importFrom(browser, listOf("example.com")).map { it.browserName to it.cookie }
        )
        assertEquals(emptyList<File>(), leftovers())
    }

    @Test
    fun startupRemovesOnlyStaleCookieCopies() {
        val stale = touch("browser-cookies-1.db")
        val other = touch("keep.db")
        BrowserCookieImporter.deleteStaleCopies(tmp.root)
        assertEquals(false to true, stale.exists() to other.exists())
    }

    @Test
    fun discoversOnlyProfilesThatHaveCookies() {
        touch("Library/Application Support/Google/Chrome/Default/Cookies")
        touch("Library/Application Support/Google/Chrome/Profile 1/Network/Cookies")
        touch("Library/Application Support/Google/Chrome/Crashpad/settings.dat")
        touch("Library/Application Support/Firefox/Profiles/x.default/cookies.sqlite")
        val found = MacChromiumCookies.discoverBrowsers(tmp.root)
        assertEquals(listOf("Chrome", "Firefox"), found.map { it.displayName })
        assertEquals(listOf("Default", "Profile 1"), found[0].profileDirs.map { it.name })
        assertEquals("Chrome Safe Storage", found[0].keychainService)
        assertNull(found[1].keychainService)
    }
}
