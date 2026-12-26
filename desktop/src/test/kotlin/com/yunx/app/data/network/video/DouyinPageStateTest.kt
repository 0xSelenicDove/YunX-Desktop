package com.yunx.app.data.network.video

import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DouyinPageStateTest {

    @Test
    fun `scripts look for exactly the requested work`() {
        val id = "7720861201596452137"

        assertTrue(DouyinPageState.readyCheckJs(id).contains("var workId = '$id';"))
        assertTrue(DouyinPageState.extractJs(id).contains("var workId = '$id';"))
    }

    @Test
    fun `an id that is not a number never reaches the page`() {
        val injected = "1'; alert(1); '"

        assertFalse(DouyinPageState.isWorkId(injected))
        assertFalse(DouyinPageState.isWorkId(""))
        assertThrows(IllegalArgumentException::class.java) { DouyinPageState.readyCheckJs(injected) }
    }

    @Test
    fun `scripts keep the dollar signs of React's own keys`() {
        val script = DouyinPageState.readyCheckJs("1")

        assertTrue(script.contains("'__reactFiber$'"))
        assertTrue(script.contains("value.$\$typeof"))
    }
}
