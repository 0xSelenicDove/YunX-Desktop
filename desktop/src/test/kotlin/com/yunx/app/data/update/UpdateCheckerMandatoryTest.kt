package com.yunx.app.data.update

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UpdateCheckerMandatoryTest {

    private val forcedRelease = UpdateChecker.Release(
        tagName = "v1.3.5",
        body = "",
        assets = emptyList(),
        publishedAt = "",
        mandatory = true,
        minMandatoryVersion = "1.3.3"
    )

    @Test
    fun `forces the update when the release ships a build for this platform`() {
        assertTrue(forcedRelease.isMandatoryFor("1.3.4", hasPlatformBuild = true))
    }

    @Test
    fun `never forces the update when the release has no build for this platform`() {
        assertFalse(forcedRelease.isMandatoryFor("1.3.4", hasPlatformBuild = false))
    }

    @Test
    fun `does not force versions older than the minimum`() {
        assertFalse(forcedRelease.isMandatoryFor("1.3.0", hasPlatformBuild = true))
    }

    @Test
    fun `reads the mandatory fields from quoted release notes`() {
        val notes = "> 强制更新：1\n> 最低强制更新版本：v1.3.3"

        assertEquals(true to "1.3.3", UpdateChecker.parseMandatory(notes))
    }
}
