package com.kishore.kotatsu

import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

object SingleInstanceManager {
    private val lockDir = File(System.getProperty("user.home"), ".kotatsu-desktop").apply { mkdirs() }
    private val portFile = File(lockDir, "instance.port")
    private var serverSocket: ServerSocket? = null

    /**
     * Returns true if this is the primary instance.
     * If another instance is already running, notifies it to focus/show and returns false.
     */
    fun acquireOrNotifyExisting(): Boolean {
        if (portFile.exists()) {
            val existingPort = portFile.readText().trim().toIntOrNull()
            if (existingPort != null && notifyExistingInstance(existingPort)) {
                return false
            }
        }

        return runCatching {
            val socket = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
            serverSocket = socket
            portFile.writeText(socket.localPort.toString())
            portFile.deleteOnExit()
            true
        }.getOrDefault(true)
    }

    private fun notifyExistingInstance(port: Int): Boolean = runCatching {
        Socket(InetAddress.getLoopbackAddress(), port).use { client ->
            client.soTimeout = 500
            client.getOutputStream().write("SHOW\n".toByteArray())
            client.getOutputStream().flush()
            val reply = client.getInputStream().bufferedReader().readLine()
            reply == "OK_KOTATSU"
        }
    }.getOrDefault(false)

    fun startListening(onShowRequested: () -> Unit) {
        val socket = serverSocket ?: return
        Thread {
            while (!socket.isClosed) {
                runCatching {
                    socket.accept().use { client ->
                        client.soTimeout = 500
                        val msg = client.getInputStream().bufferedReader().readLine()
                        if (msg == "SHOW") {
                            client.getOutputStream().write("OK_KOTATSU\n".toByteArray())
                            client.getOutputStream().flush()
                            onShowRequested()
                        }
                    }
                }
            }
        }.apply {
            isDaemon = true
            name = "KotatsuSingleInstanceListener"
            start()
        }
    }

}
