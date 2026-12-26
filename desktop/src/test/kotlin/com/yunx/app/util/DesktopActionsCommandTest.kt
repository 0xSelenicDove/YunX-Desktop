package com.yunx.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

/**
 * 「打开所在文件夹」在不同系统上使用的命令。
 *
 * 只校验命令本身，不真正执行 —— 单元测试不应弹出访达 / 资源管理器窗口。
 */
class DesktopActionsCommandTest {

    private val file = File("/tmp/a, b/桑多涅.zip")
    private val dir = File("/tmp/a, b")

    @Test
    fun macRevealsFileInFinder() {
        assertEquals(
            listOf("/usr/bin/open", "-R", file.absolutePath),
            DesktopActions.revealCommand(file, isMac = true)
        )
    }

    @Test
    fun macOpensDirectoryInFinder() {
        assertEquals(
            listOf("/usr/bin/open", dir.absolutePath),
            DesktopActions.openDirectoryCommand(dir, isMac = true)
        )
    }

    @Test
    fun otherSystemsKeepUsingExplorer() {
        assertEquals(
            listOf("explorer.exe", "/select,", file.absolutePath),
            DesktopActions.revealCommand(file, isMac = false)
        )
        assertEquals(
            listOf("explorer.exe", dir.absolutePath),
            DesktopActions.openDirectoryCommand(dir, isMac = false)
        )
    }

    @Test
    fun missingFileIsReportedAsFailure() {
        assertFalse(DesktopActions.revealFile("/nonexistent-yunx-test/none.zip"))
    }
}
