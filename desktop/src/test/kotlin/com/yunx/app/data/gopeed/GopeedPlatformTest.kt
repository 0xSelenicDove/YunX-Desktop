package com.yunx.app.data.gopeed

import org.junit.Assert.assertEquals
import org.junit.Test

class GopeedPlatformTest {
    @Test
    fun picksTheOfficialPackageForEachPlatform() {
        assertEquals("gopeed-web-v2.0.0-macos-arm64.zip", GopeedKernelProvisioner.assetName("v2.0.0", true, "aarch64"))
        assertEquals("gopeed-web-v2.0.0-macos-amd64.zip", GopeedKernelProvisioner.assetName("v2.0.0", true, "x86_64"))
        assertEquals("gopeed-web-v2.0.0-windows-amd64.zip", GopeedKernelProvisioner.assetName("v2.0.0", false, "amd64"))
    }
}
