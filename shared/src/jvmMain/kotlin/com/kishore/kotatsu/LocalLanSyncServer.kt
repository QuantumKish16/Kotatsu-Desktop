package com.kishore.kotatsu

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.security.SecureRandom
import java.util.concurrent.Executors

data class LanSyncStatus(
    val isRunning: Boolean = false,
    val hostIp: String = "127.0.0.1",
    val port: Int = 8765,
    val pairingToken: String = "",
    val lastClientSyncAt: Long = 0L,
    val lastClientAddress: String? = null,
    val lastError: String? = null
) {
    val endpointUrl: String get() = "http://$hostIp:$port"
    val pairingUri: String get() = "kotatsu-sync://pair?url=$endpointUrl&token=$pairingToken"
}

/**
 * Local Wi-Fi (LAN) synchronization server implementing Kotatsu-compatible
 * /resource/favourites, /resource/history, /resource/bookmarks, and /status endpoints.
 */
class LocalLanSyncServer(
    private val userStore: UserDataStore,
    private val onDataSynced: () -> Unit = {}
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var server: HttpServer? = null

    private val _status = MutableStateFlow(LanSyncStatus(hostIp = detectLanIp(), pairingToken = generateToken()))
    val status: StateFlow<LanSyncStatus> = _status.asStateFlow()

    @Synchronized
    fun start(port: Int = 8765) {
        if (server != null) return
        runCatching {
            val token = _status.value.pairingToken.ifBlank { generateToken() }
            val srv = HttpServer.create(InetSocketAddress("0.0.0.0", port), 0)
            srv.executor = Executors.newCachedThreadPool()

            srv.createContext("/status") { ex ->
                if (!checkAuth(ex, token)) return@createContext
                val payload = buildJsonObject {
                    put("app", "KotatsuDesktop")
                    put("protocol", "kotatsu-lan-sync-v1")
                    put("timestamp", System.currentTimeMillis())
                    put("favoritesCount", userStore.getFavorites().size)
                    put("historyCount", userStore.getHistory().size)
                    put("bookmarksCount", userStore.getBookmarks().size)
                }.toString()
                sendJson(ex, 200, payload)
            }

            srv.createContext("/resource/favourites") { ex ->
                if (!checkAuth(ex, token)) return@createContext
                handleSyncExchange(ex) { reqObj ->
                    val merged = userStore.mergeAndBuildKotatsuSyncFavouritesPayload(reqObj)
                    recordClientHit(ex)
                    merged.toString()
                }
            }

            srv.createContext("/resource/history") { ex ->
                if (!checkAuth(ex, token)) return@createContext
                handleSyncExchange(ex) { reqObj ->
                    val merged = userStore.mergeAndBuildKotatsuSyncHistoryPayload(reqObj)
                    recordClientHit(ex)
                    merged.toString()
                }
            }

            srv.createContext("/resource/bookmarks") { ex ->
                if (!checkAuth(ex, token)) return@createContext
                val listJson = json.encodeToString(userStore.getBookmarks())
                recordClientHit(ex)
                sendJson(ex, 200, listJson)
            }

            srv.start()
            server = srv
            _status.value = _status.value.copy(
                isRunning = true,
                hostIp = detectLanIp(),
                port = port,
                pairingToken = token,
                lastError = null
            )
        }.onFailure { err ->
            _status.value = _status.value.copy(isRunning = false, lastError = err.message ?: "Failed to start LAN sync")
        }
    }

    @Synchronized
    fun stop() {
        runCatching { server?.stop(0) }
        server = null
        _status.value = _status.value.copy(isRunning = false)
    }

    fun regenerateToken() {
        val newTok = generateToken()
        _status.value = _status.value.copy(pairingToken = newTok)
        if (server != null) {
            stop()
            start(_status.value.port)
        }
    }

    private fun checkAuth(ex: HttpExchange, expectedToken: String): Boolean {
        val auth = ex.requestHeaders.getFirst("Authorization").orEmpty()
        val provided = auth.removePrefix("Bearer ").trim()
        if (provided != expectedToken) {
            sendJson(ex, 401, """{"error":"Unauthorized: invalid pairing token"}""")
            return false
        }
        return true
    }

    private fun handleSyncExchange(ex: HttpExchange, processor: (JsonObject) -> String) {
        runCatching {
            val bodyStr = if (ex.requestMethod.equals("POST", ignoreCase = true)) {
                ex.requestBody.bufferedReader(Charsets.UTF_8).readText()
            } else "{}"
            val reqObj = runCatching {
                if (bodyStr.isBlank()) JsonObject(emptyMap()) else json.parseToJsonElement(bodyStr).jsonObject
            }.getOrDefault(JsonObject(emptyMap()))
            val out = processor(reqObj)
            sendJson(ex, 200, out)
        }.onFailure { err ->
            sendJson(ex, 500, """{"error":"${err.message?.replace("\"", "'") ?: "Sync error"}"}""")
        }
    }

    private fun recordClientHit(ex: HttpExchange) {
        _status.value = _status.value.copy(
            lastClientSyncAt = System.currentTimeMillis(),
            lastClientAddress = ex.remoteAddress?.address?.hostAddress
        )
        onDataSynced()
    }

    private fun sendJson(ex: HttpExchange, code: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        ex.sendResponseHeaders(code, bytes.size.toLong())
        ex.responseBody.use { it.write(bytes) }
    }

    private fun generateToken(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun detectLanIp(): String {
        return runCatching {
            NetworkInterface.getNetworkInterfaces().asSequence()
                .filter { it.isUp && !it.isLoopback && !it.isVirtual }
                .flatMap { it.inetAddresses.asSequence() }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
                ?.hostAddress ?: "127.0.0.1"
        }.getOrDefault("127.0.0.1")
    }
}
