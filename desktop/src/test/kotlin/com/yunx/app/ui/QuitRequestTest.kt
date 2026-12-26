package com.yunx.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuitRequestTest {

    @Test
    fun `a request stays pending until the app has handled it`() {
        QuitRequest.request()
        assertTrue(QuitRequest.isPending)

        QuitRequest.onHandled()
        assertFalse(QuitRequest.isPending)
    }
}
