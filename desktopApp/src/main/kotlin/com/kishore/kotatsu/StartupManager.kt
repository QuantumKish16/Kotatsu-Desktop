package com.kishore.kotatsu

import java.io.File

object StartupManager {
    private fun resolveAppExecutable(): String? {
        // 1. jpackage sets this to the real KotatsuDesktop.exe / binary path
        System.getProperty("jpackage.app-path")?.takeIf { File(it).exists() }?.let { return it }

        val os = System.getProperty("os.name").lowercase()
        if (os.contains("win")) {
            val programFiles = System.getenv("ProgramFiles") ?: "C:\\Program Files"
            val localAppData = System.getenv("LOCALAPPDATA") ?: "${System.getProperty("user.home")}\\AppData\\Local"
            listOf(
                "$programFiles\\KotatsuDesktop\\KotatsuDesktop.exe",
                "$localAppData\\KotatsuDesktop\\KotatsuDesktop.exe"
            ).firstOrNull { File(it).exists() }?.let { return it }
        } else if (os.contains("linux")) {
            listOf("/opt/kotatsudesktop/bin/KotatsuDesktop", "/usr/bin/kotatsudesktop")
                .firstOrNull { File(it).exists() }?.let { return it }
        }

        val cmd = ProcessHandle.current().info().command().orElse(null)
        return cmd?.takeIf { !it.endsWith("java.exe", ignoreCase = true) && !it.endsWith("/java") }
    }

    fun setAutoStartEnabled(enabled: Boolean) {
        val os = System.getProperty("os.name").lowercase()

        when {
            os.contains("win") -> {
                val regKey = """HKCU\Software\Microsoft\Windows\CurrentVersion\Run"""
                if (enabled) {
                    val appPath = resolveAppExecutable() ?: return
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
                    val appPath = resolveAppExecutable() ?: return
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