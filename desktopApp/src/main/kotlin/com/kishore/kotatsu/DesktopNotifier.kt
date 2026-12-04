package com.kishore.kotatsu

import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.image.BufferedImage

object DesktopNotifier {
    private var trayIcon: TrayIcon? = null

    fun notifyNewChapters(title: String, message: String) {

        runCatching {
            if (!SystemTray.isSupported()) return
            val tray = SystemTray.getSystemTray()
            val icon = trayIcon ?: run {
                val img = BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB).apply {
                    val g = createGraphics()
                    g.color = java.awt.Color(0x67, 0x50, 0xA4)
                    g.fillOval(1, 1, 14, 14)
                    g.dispose()
                }
                TrayIcon(img, "Kotatsu Desktop").apply {
                    isImageAutoSize = true
                    tray.add(this)
                }.also { trayIcon = it }
            }
            icon.displayMessage(title, message, TrayIcon.MessageType.INFO)

        }

    }


}
