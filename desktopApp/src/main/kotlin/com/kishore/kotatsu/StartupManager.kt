package com.kishore.kotatsu

import java.io.File

object StartupManager {
    fun setAutoStartEnabled(enabled: Boolean) {
        val os = System.getProperty("os.name").lowercase()
        val appPath = ProcessHandle.current().info().command().orElse(null) ?: return

        when {
            os.contains("win") -> {
                val regKey = """HKCU\Software\Microsoft\Windows\CurrentVersion\Run"""
                if (enabled) {
                    val cmd = "\"$appPath\" --minimized"
                    ProcessBuilder("reg", "add", regKey, "/v", "KotatsuDesktop", "/t", "REG_SZ", "/d", cmd, "/f")
                        .start().waitFor()
                } else {
                    ProcessBuilder("reg", "delete", regKey, "/v", "KotatsuDesktop", "/f")
                        .start().waitFor()
                }
            }
            os.contains("linux") -> {
                val autostartDir = File(System.getProperty("user.home"), ".config/autostart").apply { mkdirs() }
                val desktopFile = File(autostartDir, "kotatsu-desktop.desktop")
                if (enabled) {
                    desktopFile.writeText(
                        """
                        [Desktop Entry]
                        Type=Application
                        Name=Kotatsu Desktop
                        Exec="$appPath" --minimized
                        X-GNOME-Autostart-enabled=true
                        """.trimIndent()
                    )
                } else {
                    desktopFile.delete()
                }
            }
        }
    }
}
