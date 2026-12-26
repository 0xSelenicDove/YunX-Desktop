package com.yunx.app.data.update

import com.yunx.app.data.security.MacKeychain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 用真实的签名应用和磁盘映像走完整个流程（只在 Mac 上运行） */
class MacUpdaterTest {

    // 路径带空格和引号：脚本参数必须原样传递
    private val root = Files.createTempDirectory("yunx update 'test'").toFile().canonicalFile
    private val installed = File(root, "Applications/YunX-Desktop.app")
    private val staging = File(root, "Applications/.YunX-Desktop-update")
    private val work = File(root, "work")
    private val opener = File(root, "open")
    private val opened = File(root, "opened")
    private val server = MockWebServer()
    private val updater = MacUpdater(installed, work, opener.path) { OkHttpClient() }

    @Before
    fun setUp() {
        assumeTrue(MacKeychain.isMac)
        makeApp(installed, "1.0.0")
        server.start()
        // 代替 /usr/bin/open：记下参数；缺少 Info.plist 的应用算打不开
        opener.writeText(
            "#!/bin/sh\nfor last; do :; done\nprintf '%s\\n' \"$*\" >> \"\$(dirname \"$0\")/opened\"\n" +
                "[ -f \"\$last/Contents/Info.plist\" ]\n"
        )
        opener.setExecutable(true)
    }

    @After
    fun cleanup() {
        runCatching { server.shutdown() }
        root.deleteRecursively()
    }

    private fun sh(vararg command: String) {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        val output = process.inputStream.readBytes().decodeToString()
        check(process.waitFor() == 0) { "${command.toList()}: $output" }
    }

    private fun makeApp(app: File, version: String, id: String = "com.yunx.desktop") {
        val launcher = File(app, "Contents/MacOS/YunX-Desktop").apply { parentFile.mkdirs() }
        launcher.writeText("#!/bin/sh\nexit 0\n")
        launcher.setExecutable(true)
        File(app, "Contents/Info.plist").writeText(
            """<?xml version="1.0" encoding="UTF-8"?>
            <plist version="1.0"><dict>
            <key>CFBundleIdentifier</key><string>$id</string>
            <key>CFBundleExecutable</key><string>YunX-Desktop</string>
            <key>CFBundlePackageType</key><string>APPL</string>
            <key>CFBundleShortVersionString</key><string>$version</string>
            </dict></plist>"""
        )
        sh("/usr/bin/codesign", "--force", "--sign", "-", app.path)
    }

    private fun makeImage(version: String, id: String = "com.yunx.desktop", tamper: Boolean = false): ByteArray =
        // 生成映像要几秒，相同内容的只做一次
        images.getOrPut("$version $id $tamper") { buildImage(version, id, tamper) }

    private fun buildImage(version: String, id: String, tamper: Boolean): ByteArray {
        val source = File(root, "source").apply { deleteRecursively() }
        makeApp(File(source, "YunX-Desktop.app"), version, id)
        if (tamper) File(source, "YunX-Desktop.app/Contents/MacOS/YunX-Desktop").appendText("echo changed\n")
        val image = File(root, "image.dmg").apply { delete() }
        sh("/usr/bin/hdiutil", "create", "-quiet", "-fs", "HFS+", "-srcfolder", source.path, image.path)
        return image.readBytes()
    }

    private fun assetFor(image: ByteArray, digest: String? = sha256(image)) =
        UpdateChecker.Asset("update.dmg", server.url("/direct").toString(), image.size.toLong(), digest)

    private fun sha256(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun serve(bytes: ByteArray) = server.enqueue(MockResponse().setBody(Buffer().write(bytes)))

    private fun prepare(asset: UpdateChecker.Asset) = runBlocking {
        updater.prepare(asset, TAG, listOf(server.url("/mirror").toString(), asset.downloadUrl)) { _, _ -> }
    }

    private fun prepareNewVersion() {
        val image = makeImage("2.0.0")
        serve(image)
        prepare(assetFor(image))
    }

    private fun version() = File(installed, "Contents/Info.plist").readText()
        .substringAfter("CFBundleShortVersionString</key><string>").substringBefore("<")

    private fun finishedProcess(): Long = ProcessBuilder("/usr/bin/true").start().also { it.waitFor() }.pid()

    private fun install(dataDir: String? = null): Int =
        assertNotNull(updater.installAfterExit(finishedProcess(), dataDir)).waitFor()

    @Test
    fun `replaces the app only after it exits and cleans up`() {
        prepareNewVersion()
        assertEquals("1.0.0", version())

        val running = ProcessBuilder("/bin/sleep", "30").start()
        val helper = assertNotNull(updater.installAfterExit(running.pid(), dataDir = null))
        Thread.sleep(500)
        assertEquals("1.0.0", version())
        running.destroy()
        running.waitFor()

        assertEquals(0, helper.waitFor())
        assertEquals("2.0.0", version())
        assertEquals(listOf("YunX-Desktop.app"), installed.parentFile.list()?.toList())
        assertFalse(File(work, "update.dmg").exists())
        assertFalse(opened.exists())
        assertFalse(updater.consumeLastFailure())
    }

    @Test
    fun `reopens the new version with the same data folder when asked`() {
        prepareNewVersion()
        updater.requestRelaunch(true)

        assertEquals(0, install(dataDir = "/tmp/my data"))
        assertEquals("-n --env YUNX_DESKTOP_DATA_DIR=/tmp/my data ${installed.path}\n", opened.readText())
    }

    @Test
    fun `uses the direct address when the mirror sends something else`() {
        val image = makeImage("2.0.0")
        serve("not the update".toByteArray())
        serve(image)
        prepare(assetFor(image))

        assertEquals(TAG, updater.readyTag)
        assertEquals("/mirror", server.takeRequest().path)
        assertEquals("/direct", server.takeRequest().path)
    }

    @Test
    fun `refuses a download that does not match the digest`() {
        val image = makeImage("2.0.0")
        repeat(2) { serve(image) }

        assertFailsWith<MacUpdateException> { prepare(assetFor(image, digest = "0".repeat(64))) }
        assertNothingChanged()
    }

    @Test
    fun `refuses a release without a digest`() {
        assertFailsWith<MacUpdateException> { prepare(assetFor(ByteArray(1), digest = null)) }
        assertEquals(0, server.requestCount)
        assertNothingChanged()
    }

    @Test
    fun `refuses an image with another app`() = assertRefused(makeImage("2.0.0", id = "com.example.other"))

    @Test
    fun `refuses an image with another version`() = assertRefused(makeImage("1.9.0"))

    @Test
    fun `refuses an app with a broken signature`() = assertRefused(makeImage("2.0.0", tamper = true))

    private fun assertRefused(image: ByteArray) {
        serve(image)
        assertFailsWith<MacUpdateException> { prepare(assetFor(image)) }
        assertNothingChanged()
    }

    @Test
    fun `puts the old version back and reopens it when the new one cannot be opened`() {
        prepareNewVersion()
        File(staging, "new.app/Contents/Info.plist").delete()
        updater.requestRelaunch(true)

        assertEquals(1, install())
        assertEquals("1.0.0", version())
        assertEquals(2, opened.readLines().size)
        assertEquals(listOf("YunX-Desktop.app"), installed.parentFile.list()?.toList())
        assertTrue(updater.consumeLastFailure())
        assertFalse(updater.consumeLastFailure())
    }

    @Test
    fun `cancelling stops a stalled download right away`() = runBlocking {
        server.enqueue(MockResponse().setBody("x".repeat(1000)).setBodyDelay(30, TimeUnit.SECONDS))
        val asset = assetFor(ByteArray(1000))
        val job = launch(Dispatchers.Default) { updater.prepare(asset, TAG, listOf(asset.downloadUrl)) { _, _ -> } }
        assertNotNull(server.takeRequest(5, TimeUnit.SECONDS))
        delay(300)

        withTimeout(3000) { job.cancelAndJoin() }
        assertNothingChanged()
    }

    @Test
    fun `keeps the app when the staged version is gone`() {
        prepareNewVersion()
        staging.deleteRecursively()

        assertEquals(1, install())
        assertEquals("1.0.0", version())
        assertTrue(updater.consumeLastFailure())
    }

    @Test
    fun `explains why an install location cannot be updated`() {
        val outside = File(root, "data").apply { mkdirs() }
        val inside = File(installed, "Contents/MacOS/data").apply { mkdirs() }

        assertNull(MacUpdater.unavailableReason(installed, listOf(outside)))
        assertNotNull(MacUpdater.unavailableReason(installed, listOf(outside, inside)))
        assertNotNull(MacUpdater.unavailableReason(null, emptyList()))
        assertNotNull(MacUpdater.unavailableReason(File("/Volumes/YunX-Desktop/YunX-Desktop.app"), emptyList()))
        assertNotNull(MacUpdater.unavailableReason(File("/private/var/x/AppTranslocation/y/d/YunX-Desktop.app"), emptyList()))
        assertEquals(installed, MacUpdater.bundleOf(File(installed, "Contents/MacOS/YunX-Desktop").path))
        assertNull(MacUpdater.bundleOf(File(root, "bin/java").path))
    }

    private fun assertNothingChanged() {
        assertNull(updater.readyTag)
        assertNull(updater.installAfterExit(finishedProcess(), dataDir = null))
        assertEquals("1.0.0", version())
        assertFalse(staging.exists())
    }

    private companion object {
        const val TAG = "v2.0.0-macos"
        val images = mutableMapOf<String, ByteArray>()
    }
}
