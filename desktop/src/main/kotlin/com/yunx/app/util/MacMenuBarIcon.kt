package com.yunx.app.util

import java.awt.Component
import java.awt.Event
import java.awt.Image
import java.awt.MenuItem
import java.awt.Point
import java.awt.PopupMenu
import java.awt.TrayIcon
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.image.BaseMultiResolutionImage
import javax.imageio.ImageIO

/**
 * macOS 菜单栏图标：单色模板图（系统按浅色 / 深色菜单栏自动着色）+ 原生菜单。
 *
 * 左键由 AWT 直接弹出菜单；右键 AWT 只派发鼠标事件，需要自己弹出同一个菜单。
 */
internal object MacMenuBarIcon {
    private const val TAG = "YunX-Tray"

    fun create(onShow: () -> Unit, onQuit: () -> Unit): TrayIcon {
        // 必须在 AWT 第一次创建菜单栏图标之前设置
        System.setProperty("apple.awt.enableTemplateImages", "true")
        val menu = PopupMenu().apply {
            add(item("显示主窗口", onShow))
            addSeparator()
            add(item("退出 YunX-Desktop", onQuit))
        }
        return TrayIcon(loadImage(), "云析 YunX-Desktop", menu).apply {
            addMouseListener(object : MouseAdapter() {
                override fun mousePressed(e: MouseEvent) {
                    if (e.button == MouseEvent.BUTTON3) showMenu(menu, e.x, e.y)
                }
            })
        }
    }

    private fun item(label: String, action: () -> Unit) =
        MenuItem(label).apply { addActionListener { action() } }

    /** 1x / 2x 两张图，Retina 屏上保持清晰 */
    internal fun loadImage(): Image = BaseMultiResolutionImage(read("tray_mac.png"), read("tray_mac@2x.png"))

    private fun read(name: String): Image =
        checkNotNull(MacMenuBarIcon::class.java.getResource("/$name")) { "缺少资源 $name" }.let(ImageIO::read)

    /**
     * PopupMenu.show 要求挂在一个可见窗口上，而主窗口可能已隐藏，所以直接调用菜单的原生 peer。
     * 依赖 build.gradle.kts 里的 --add-opens（sun.awt、sun.lwawt.macosx）。
     */
    @Suppress("DEPRECATION")
    private fun showMenu(menu: PopupMenu, x: Int, y: Int) {
        runCatching {
            val accessor = Class.forName("sun.awt.AWTAccessor").getMethod("getMenuComponentAccessor").invoke(null)
            val peer = Class.forName("sun.awt.AWTAccessor\$MenuComponentAccessor")
                .getMethod("getPeer", java.awt.MenuComponent::class.java).invoke(accessor, menu)
            val screenOrigin = object : Component() {
                override fun getLocationOnScreen() = Point(0, 0)
            }
            peer.javaClass.getMethod("show", Event::class.java)
                .apply { isAccessible = true }
                .invoke(peer, Event(screenOrigin, 0L, 0, x, y, 0, 0))
        }.onFailure { Log.w(TAG, "弹出菜单栏菜单失败：$it") }
    }
}
