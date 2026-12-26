package com.yunx.app.data.update

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateCheckerMacTest {

    private fun asset(name: String) = UpdateChecker.Asset(name, "https://example.com/$name")

    @Test
    fun `checks the macOS fork on a Mac and upstream elsewhere`() {
        assertEquals("0xSelenicDove/YunX-Desktop", UpdateChecker.releaseRepo(isMac = true))
        assertEquals("tidain/YunX-Desktop", UpdateChecker.releaseRepo(isMac = false))
    }

    @Test
    fun `links to the macOS fork on a Mac and upstream elsewhere`() {
        assertEquals("https://github.com/0xSelenicDove/YunX-Desktop", UpdateChecker.repoUrl(isMac = true))
        assertEquals("https://github.com/tidain/YunX-Desktop", UpdateChecker.repoUrl(isMac = false))
    }

    @Test
    fun `leaves the build number out of the first Mac build of a version`() {
        assertEquals("1.3.5-macos", UpdateChecker.versionName("1.3.5", macBuild = 1, isMac = true))
        assertEquals("1.3.5", UpdateChecker.versionName("1.3.5", macBuild = 1, isMac = false))
    }

    @Test
    fun `orders releases without a build number`() {
        assertTrue(UpdateChecker.compareVersions("v1.3.5-macos", "1.3.4-macos.4") > 0)
        assertTrue(UpdateChecker.compareVersions("v1.3.5-macos.2", "1.3.5-macos") > 0)
        assertTrue(UpdateChecker.compareVersions("v1.3.6-macos", "1.3.5-macos.2") > 0)
        assertEquals(0, UpdateChecker.compareVersions("v1.3.5-macos", "1.3.5-macos"))
        assertTrue(UpdateChecker.compareVersions("v1.3.4-macos", "1.3.4-macos.4") < 0)
    }

    @Test
    fun `adds the build number to later Mac builds only on a Mac`() {
        assertEquals("1.3.4-macos.2", UpdateChecker.versionName("1.3.4", macBuild = 2, isMac = true))
        assertEquals("1.3.4", UpdateChecker.versionName("1.3.4", macBuild = 2, isMac = false))
    }

    @Test
    fun `offers a newer Mac build of the same version`() {
        assertTrue(UpdateChecker.compareVersions("v1.3.4-macos.3", "1.3.4-macos.2") > 0)
        assertTrue(UpdateChecker.compareVersions("v1.3.4-macos.10", "1.3.4-macos.9") > 0)
        assertTrue(UpdateChecker.compareVersions("v1.3.5-macos.1", "1.3.4-macos.9") > 0)
    }

    @Test
    fun `does not offer the same or an older Mac build`() {
        assertEquals(0, UpdateChecker.compareVersions("v1.3.4-macos.2", "1.3.4-macos.2"))
        assertTrue(UpdateChecker.compareVersions("v1.3.4-macos.1", "1.3.4-macos.2") < 0)
    }

    @Test
    fun `reads the digest and app version of a release`() {
        assertEquals("ab".repeat(32), UpdateChecker.parseSha256("sha256:" + "AB".repeat(32)))
        assertNull(UpdateChecker.parseSha256(""))
        assertNull(UpdateChecker.parseSha256("sha512:" + "ab".repeat(32)))
        assertEquals("1.3.5", UpdateChecker.baseVersion("v1.3.5-macos"))
        assertEquals("1.3.5", UpdateChecker.baseVersion("v1.3.5-macos.2"))
    }

    @Test
    fun `picks the disk image for this Mac's processor`() {
        val arm = asset("YunX-Desktop-1.3.4-macos-arm64.dmg")
        val intel = asset("YunX-Desktop-1.3.4-macos-x86_64.dmg")
        val assets = listOf(asset("YunX-Desktop-setup.exe"), asset("${arm.name}.sha256"), intel, arm)

        assertEquals(arm, UpdateChecker.macInstaller(assets, arch = "aarch64"))
        assertEquals(intel, UpdateChecker.macInstaller(assets, arch = "x86_64"))
    }

    @Test
    fun `offers no installer when the release has none for this Mac`() {
        val assets = listOf(asset("YunX-Desktop-1.3.4-macos-arm64.dmg"), asset("YunX-Desktop.zip"))

        assertNull(UpdateChecker.macInstaller(assets, arch = "x86_64"))
    }
}
