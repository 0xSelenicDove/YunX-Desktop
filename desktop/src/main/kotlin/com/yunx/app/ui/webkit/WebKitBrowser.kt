package com.yunx.app.ui.webkit

import androidx.compose.ui.awt.ComposeWindow
import com.yunx.app.ui.browser.EmbeddedBrowser
import java.awt.Color
import java.awt.Point
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.HierarchyBoundsAdapter
import java.awt.event.HierarchyEvent
import javax.swing.JPanel
import javax.swing.SwingUtilities

/**
 * macOS 登录页用的系统 WebKit 视图。
 *
 * WebKit 视图直接加在窗口的内容视图上，盖住 [component] 所在的位置；[component] 只负责占位，
 * 每次移动或缩放时把新位置同步过去。
 */
class WebKitBrowser(url: String) : EmbeddedBrowser {

    private val page = WebKitBridge.open(url)

    override val component: JPanel = object : JPanel() {
        override fun addNotify() {
            super.addNotify()
            SwingUtilities.invokeLater { syncPosition() }
            WebKitBridge.setVisible(page, true)
        }

        override fun removeNotify() {
            WebKitBridge.setVisible(page, false)
            super.removeNotify()
        }

        override fun doLayout() {
            super.doLayout()
            syncPosition()
        }
    }.apply {
        background = Color.WHITE
        addComponentListener(object : ComponentAdapter() {
            override fun componentResized(e: ComponentEvent) = syncPosition()
            override fun componentMoved(e: ComponentEvent) = syncPosition()
        })
        addHierarchyBoundsListener(object : HierarchyBoundsAdapter() {
            override fun ancestorMoved(e: HierarchyEvent) = syncPosition()
            override fun ancestorResized(e: HierarchyEvent) = syncPosition()
        })
    }

    private fun syncPosition() {
        val window = SwingUtilities.getWindowAncestor(component) as? ComposeWindow ?: return
        if (!component.isShowing || component.width <= 0 || component.height <= 0) return
        val origin = SwingUtilities.convertPoint(component, Point(0, 0), window)
        WebKitBridge.place(
            page,
            window.windowHandle,
            x = (origin.x - window.insets.left).toDouble(),
            y = (origin.y - window.insets.top).toDouble(),
            width = component.width.toDouble(),
            height = component.height.toDouble()
        )
    }

    override val canLeaveWindow: Boolean get() = true

    override suspend fun runScript(script: String) {
        WebKitBridge.evaluate(page, script)
    }

    suspend fun evaluate(script: String): ScriptResult = WebKitBridge.evaluate(page, script)

    override fun reload() = WebKitBridge.reload(page)

    override fun close() = WebKitBridge.close(page)
}
