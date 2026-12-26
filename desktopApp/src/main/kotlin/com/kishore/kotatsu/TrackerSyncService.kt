package com.kishore.kotatsu

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.time.Instant
import java.util.concurrent.TimeUnit

data class TrackerSearchHit(
    val trackerId: String,
    val remoteSeriesId: String,
    val title: String,
    val coverUrl: String?,
    val totalChapters: Int?,
    val siteUrl: String
)

data class MangaBakaTokenBundle(
    val accessToken: String,
    val refreshToken: String,
    val expiresAt: Long // Epoch seconds
)

object TrackerSyncService {

    private const val ANILIST_OAUTH_AUTHORIZE_URL = "https://" + "anilist.co" + "/api/v2/oauth/authorize"
    private const val ANILIST_CLIENT_ID = "58848"
    private const val ANILIST_GRAPHQL_URL = "https://" + "graphql.anilist.co"
    private const val MANGABAKA_API_BASE = "https://" + "api.mangabaka.org/v2"
    private const val MANGABAKA_OAUTH_AUTHORIZE_URL = "https://" + "mangabaka.org" + "/auth/oauth2/authorize"
    private const val MANGABAKA_OAUTH_TOKEN_URL = "https://" + "mangabaka.org" + "/auth/oauth2/token"
    private const val MANGABAKA_CLIENT_ID = "iendkHMjyIYUpFHzYIJPLpxZguQeEiIk"

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val mbRefreshMutex = Mutex()

    // --- 1. VERIFY TOKENS & OAUTH LOGIN ---

    suspend fun verifyAniListToken(token: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject {
                put("query", "query { Viewer { id name } }")
            }.toString()

            val req = Request.Builder()
                .url(ANILIST_GRAPHQL_URL)
                .header("Authorization", "Bearer ${token.trim()}")
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("AniList HTTP ${resp.code}")
                val viewer = json.parseToJsonElement(body).jsonObject["data"]
                    ?.jsonObject?.get("Viewer")?.jsonObject
                    ?: error("Invalid AniList token")
                viewer["name"]?.jsonPrimitive?.content ?: "Connected"
            }
        }
    }

    suspend fun loginAniListOAuth(
        openBrowser: (String) -> Unit
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val tokenDeferred = kotlinx.coroutines.CompletableDeferred<String>()
            val server = com.sun.net.httpserver.HttpServer.create(
                java.net.InetSocketAddress("127.0.0.1", 43822),
                0
            )

            // 1. Browser hits /callback#access_token=... -> JS extracts hash and sends to /token
            server.createContext("/callback") { exchange ->
                val html = """
                    <!DOCTYPE html>
                    <html>
                    <body style="font-family:sans-serif;background:#121212;color:#eee;text-align:center;padding-top:60px;">
                        <h2 id="msg">Completing AniList login...</h2>
                        <script>
                            const p = new URLSearchParams(window.location.hash.substring(1));
                            const t = p.get('access_token');
                            if (t) {
                                fetch('/token?access_token=' + encodeURIComponent(t))
                                    .then(() => document.getElementById('msg').innerText = 'Connected to Kotatsu-Redo (Fork)! You can close this tab.');
                            } else {
                                fetch('/token?error=missing_token');
                                document.getElementById('msg').innerText = 'AniList login canceled or failed.';
                            }
                        </script>
                    </body>
                    </html>
                """.trimIndent().toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
                exchange.sendResponseHeaders(200, html.size.toLong())
                exchange.responseBody.use { it.write(html) }
            }

            // 2. Receive access_token from the page's fetch() call
            server.createContext("/token") { exchange ->
                val rawQuery = exchange.requestURI.rawQuery.orEmpty()
                val token = rawQuery.split("&")
                    .firstOrNull { it.startsWith("access_token=") }
                    ?.substringAfter("access_token=")
                    ?.let { java.net.URLDecoder.decode(it, "UTF-8") }

                val ok = "OK".toByteArray(Charsets.UTF_8)
                exchange.sendResponseHeaders(200, ok.size.toLong())
                exchange.responseBody.use { it.write(ok) }

                if (!token.isNullOrBlank()) {
                    tokenDeferred.complete(token)
                } else {
                    tokenDeferred.completeExceptionally(IllegalStateException("AniList authorization canceled or no token returned"))
                }
            }

            server.executor = java.util.concurrent.Executors.newSingleThreadExecutor()
            server.start()

            try {
                val authUrl = "$ANILIST_OAUTH_AUTHORIZE_URL?client_id=$ANILIST_CLIENT_ID&response_type=token"
                openBrowser(authUrl)

                val accessToken = kotlinx.coroutines.withTimeout(180_000L) {
                    tokenDeferred.await()
                }
                val username = verifyAniListToken(accessToken).getOrThrow()
                accessToken to username
            } finally {
                server.stop(0)
            }
        }
    }


    suspend fun verifyMangaBakaToken(token: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = token.trim().removePrefix("Bearer ").trim()
            val req = Request.Builder()
                .url("$MANGABAKA_API_BASE/my/library?limit=1")
                .header("Authorization", "Bearer $clean")
                .header("Accept", "application/json")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("MangaBaka HTTP ${resp.code}: ${body.take(180)}")
                }
                "Connected to MangaBaka!"
            }
        }
    }

    suspend fun loginMangaBakaOAuth(
        openBrowser: (String) -> Unit
    ): Result<MangaBakaTokenBundle> = withContext(Dispatchers.IO) {
        runCatching {
            val serverSocket = java.net.ServerSocket(8765)
            serverSocket.soTimeout = 120_000
            val redirectUri = "http://" + "127.0.0.1" + ":8765/callback"

            val verifierBytes = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
            val codeVerifier = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(verifierBytes)
            val digest = java.security.MessageDigest.getInstance("SHA-256").digest(codeVerifier.toByteArray())
            val codeChallenge = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(digest)

            val stateBytes = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
            val expectedState = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(stateBytes)

            val scopes = "openid profile library.read library.write offline_access"
            val authUrl = MANGABAKA_OAUTH_AUTHORIZE_URL +
                    "?response_type=code" +
                    "&client_id=$MANGABAKA_CLIENT_ID" +
                    "&redirect_uri=${URLEncoder.encode(redirectUri, "UTF-8")}" +
                    "&scope=${URLEncoder.encode(scopes, "UTF-8").replace("+", "%20")}" +
                    "&state=$expectedState" +
                    "&code_challenge=$codeChallenge" +
                    "&code_challenge_method=S256"

            openBrowser(authUrl)

            val authCode = serverSocket.use { server ->
                server.accept().use { socket ->
                    val requestLine = socket.getInputStream().bufferedReader().readLine().orEmpty()
                    val html = "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\n\r\n" +
                            "<h2>Connected to Kotatsu-Redo (Fork)! You can close this tab.</h2>"
                    socket.getOutputStream().write(html.toByteArray())
                    socket.getOutputStream().flush()

                    val returnedState = Regex("[?&]state=([^&\\s]+)").find(requestLine)?.groupValues?.get(1)
                    if (returnedState != null && returnedState != expectedState) {
                        error("OAuth state mismatch")
                    }
                    Regex("[?&]code=([^&\\s]+)").find(requestLine)?.groupValues?.get(1)
                        ?: error("Authorization canceled or missing code")
                }
            }

            val formBody = FormBody.Builder()
                .add("grant_type", "authorization_code")
                .add("code", authCode)
                .add("redirect_uri", redirectUri)
                .add("client_id", MANGABAKA_CLIENT_ID)
                .add("code_verifier", codeVerifier)
                .build()

            exchangeMangaBakaToken(formBody)
        }
    }

    /**
     * Thread-safe token rotation: returns a valid access token, refreshing and
     * immediately persisting the rotated refresh_token if within 5 minutes of expiry.
     */
    suspend fun ensureValidMangaBakaToken(
        appSettings: AppSettings,
        onSaveSettings: (AppSettings) -> Unit
    ): String = mbRefreshMutex.withLock {
        val currentAccess = appSettings.mangabakaAccessToken.trim().removePrefix("Bearer ").trim()
        val currentRefresh = appSettings.mangabakaRefreshToken.trim()
        if (currentAccess.isBlank()) error("MangaBaka not logged in")

        val nowEpoch = Instant.now().epochSecond
        val needsRefresh = appSettings.mangabakaExpiresAt > 0L &&
                (nowEpoch + 300L) >= appSettings.mangabakaExpiresAt

        if (!needsRefresh || currentRefresh.isBlank()) {
            return@withLock currentAccess
        }

        val formBody = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("refresh_token", currentRefresh)
            .add("client_id", MANGABAKA_CLIENT_ID)
            .build()

        val rotated = withContext(Dispatchers.IO) {
            runCatching { exchangeMangaBakaToken(formBody) }
        }.getOrElse { err ->
            // If refresh token was revoked/invalid_grant, clear tokens so user knows to re-login
            if (err.message?.contains("invalid_grant", ignoreCase = true) == true) {
                onSaveSettings(
                    appSettings.copy(
                        mangabakaAccessToken = "",
                        mangabakaRefreshToken = "",
                        mangabakaExpiresAt = 0L
                    )
                )
                error("MangaBaka session expired. Please sign in again.")
            }
            throw err
        }

        onSaveSettings(
            appSettings.copy(
                mangabakaAccessToken = rotated.accessToken,
                mangabakaRefreshToken = rotated.refreshToken.ifBlank { currentRefresh },
                mangabakaExpiresAt = rotated.expiresAt
            )
        )
        rotated.accessToken
    }

    private fun exchangeMangaBakaToken(formBody: FormBody): MangaBakaTokenBundle {
        val tokenReq = Request.Builder()
            .url(MANGABAKA_OAUTH_TOKEN_URL)
            .header("Accept", "application/json")
            .post(formBody)
            .build()

        return client.newCall(tokenReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("Token exchange failed (${resp.code}): $body")
            val obj = json.parseToJsonElement(body).jsonObject
            val access = obj["access_token"]?.jsonPrimitive?.content
                ?: error("No access_token in response")
            val refresh = obj["refresh_token"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val expiresAt = obj["expires_at"]?.jsonPrimitive?.longOrNull
                ?: (Instant.now().epochSecond + (obj["expires_in"]?.jsonPrimitive?.longOrNull ?: 604800L))
            MangaBakaTokenBundle(access, refresh, expiresAt)
        }
    }

    // --- 2. SEARCH SERIES ON ANILIST OR MANGABAKA ---

    suspend fun searchSeries(
        trackerId: String,
        query: String,
        token: String
    ): Result<List<TrackerSearchHit>> = withContext(Dispatchers.IO) {
        runCatching {
            if (trackerId == "ANILIST") {
                val gql = """
                    query (${"$"}search: String) {
                      Page(page: 1, perPage: 10) {
media(search: ${"$"}search, type: MANGA) {
id
chapters
siteUrl
title { romaji english }
coverImage { medium }
}
}
}
""".trimIndent()
                val payload = buildJsonObject {
                    put("query", gql)
                    put("variables", buildJsonObject { put("search", query) })
                }.toString()
                val reqBuilder = Request.Builder()
                    .url(ANILIST_GRAPHQL_URL)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .post(payload.toRequestBody(jsonMediaType))
                if (token.isNotBlank()) {
                    reqBuilder.header("Authorization", "Bearer ${token.trim()}")
                }
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error("AniList search failed (${resp.code})")
                    val items = json.parseToJsonElement(body).jsonObject["data"]
                        ?.jsonObject?.get("Page")?.jsonObject?.get("media")?.jsonArray.orEmpty()
                    items.mapNotNull { el ->
                        val obj = el.jsonObject
                        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        val titleObj = obj["title"]?.jsonObject
                        val title = titleObj?.get("english")?.jsonPrimitive?.contentOrNull
                            ?: titleObj?.get("romaji")?.jsonPrimitive?.contentOrNull
                            ?: "Unknown"
                        val cover = obj["coverImage"]?.jsonObject?.get("medium")?.jsonPrimitive?.contentOrNull
                        val chapters = obj["chapters"]?.jsonPrimitive?.intOrNull
                        val url = obj["siteUrl"]?.jsonPrimitive?.contentOrNull
                            ?: "https://anilist.co"
                        TrackerSearchHit("ANILIST", id, title, cover, chapters, url)
                    }
                }
            } else {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val reqBuilder = Request.Builder()
                    .url("https://" + "api.mangabaka.org/v1/series/search?q=$encoded&limit=10")
                    .header("Accept", "application/json")
                    .get()
                val clean = token.trim().removePrefix("Bearer ").trim()
                if (clean.isNotBlank()) {
                    reqBuilder.header("Authorization", "Bearer $clean")
                }
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error("MangaBaka search failed (${resp.code})")
                    val root = json.parseToJsonElement(body).jsonObject
                    val dataArr = root["data"]?.jsonArray ?: root["results"]?.jsonArray.orEmpty()
                    dataArr.mapNotNull { el ->
                        val obj = el.jsonObject
                        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        val title = obj["title"]?.jsonPrimitive?.contentOrNull
                            ?: obj["titles"]?.jsonObject?.get("en")?.jsonPrimitive?.contentOrNull
                            ?: "Series #$id"
                        val cover = obj["cover"]?.jsonObject?.get("small")?.jsonPrimitive?.contentOrNull
                            ?: obj["cover_url"]?.jsonPrimitive?.contentOrNull
                        val chapters = obj["total_chapters"]?.jsonPrimitive?.intOrNull
                            ?: obj["chapters"]?.jsonPrimitive?.intOrNull
                        TrackerSearchHit(
                            trackerId = "MANGABAKA",
                            remoteSeriesId = id,
                            title = title,
                            coverUrl = cover,
                            totalChapters = chapters,
                            siteUrl = "https://" + "mangabaka.org/series/$id"
                        )
                    }
                }
            }
        }
    }
    // --- 3. SYNC CHAPTER PROGRESS TO REMOTE TRACKER ---
    suspend fun updateProgress(
        binding: TrackedMangaBinding,
        chapterNumber: Int,
        appSettings: AppSettings,
        onSaveSettings: (AppSettings) -> Unit = {}
    ): Result<TrackedMangaBinding> = withContext(Dispatchers.IO) {
        runCatching {
            val safeChapter = chapterNumber.coerceAtLeast(1)
            val newStatus = if (binding.totalRemoteChapters != null && safeChapter >= binding.totalRemoteChapters!!) {
                "COMPLETED"
            } else {
                "CURRENT"
            }
            if (binding.trackerId == "ANILIST") {
                val token = appSettings.anilistAccessToken.trim()
                if (token.isBlank()) error("AniList not logged in")
                val mutation = """
mutation (${"$"}mediaId: Int, ${"$"}progress: Int, ${"$"}status: MediaListStatus) {
SaveMediaListEntry(mediaId: ${"$"}mediaId, progress: ${"$"}progress, status: ${"$"}status) {
id
progress
status
}
}
""".trimIndent()
                val payload = buildJsonObject {
                    put("query", mutation)
                    put("variables", buildJsonObject {
                        put("mediaId", binding.remoteSeriesId.toInt())
                        put("progress", safeChapter)
                        put("status", newStatus)
                    })
                }.toString()
                val req = Request.Builder()
                    .url(ANILIST_GRAPHQL_URL)
                    .header("Authorization", "Bearer $token")
                    .header("Content-Type", "application/json")
                    .post(payload.toRequestBody(jsonMediaType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("AniList sync failed (${resp.code})")
                }
            } else if (binding.trackerId == "MANGABAKA") {
                val validToken = ensureValidMangaBakaToken(appSettings, onSaveSettings)
                val mbState = when (newStatus) {
                    "COMPLETED" -> "completed"
                    else -> "reading"
                }
                val payload = buildJsonObject {
                    put("progress_chapter", safeChapter)
                    put("state", mbState)
                }.toString()
                val req = Request.Builder()
                    .url("$MANGABAKA_API_BASE/my/library/${binding.remoteSeriesId}")
                    .header("Authorization", "Bearer $validToken")
                    .header("Content-Type", "application/json")
                    .patch(payload.toRequestBody(jsonMediaType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("MangaBaka sync failed (${resp.code})")
                }
            }
            binding.copy(lastSyncedChapter = safeChapter, status = newStatus)
        }
    }

    // --- 4. PULL REMOTE CHAPTER PROGRESS FROM TRACKER ---

    suspend fun fetchRemoteProgress(
        binding: TrackedMangaBinding,
        appSettings: AppSettings,
        onSaveSettings: (AppSettings) -> Unit = {}
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            if (binding.trackerId == "ANILIST") {
                val token = appSettings.anilistAccessToken.trim()
                if (token.isBlank()) error("AniList not logged in")

                val query = """
                    query (${"$"}mediaId: Int) {
                      Media(id: ${"$"}mediaId, type: MANGA) {
                        mediaListEntry {
                          progress
                        }
                      }
                    }
                """.trimIndent()

                val payload = buildJsonObject {
                    put("query", query)
                    put("variables", buildJsonObject {
                        put("mediaId", binding.remoteSeriesId.toInt())
                    })
                }.toString()

                val req = Request.Builder()
                    .url(ANILIST_GRAPHQL_URL)
                    .header("Authorization", "Bearer $token")
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .post(payload.toRequestBody(jsonMediaType))
                    .build()

                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error("AniList pull failed (${resp.code})")
                    val mediaObj = json.parseToJsonElement(body).jsonObject["data"]
                        ?.jsonObject?.get("Media")?.jsonObject
                    val entryEl = mediaObj?.get("mediaListEntry")
                    if (entryEl == null || entryEl is JsonNull) {
                        0
                    } else {
                        entryEl.jsonObject["progress"]?.jsonPrimitive?.intOrNull ?: 0
                    }
                }
            } else if (binding.trackerId == "MANGABAKA") {
                val validToken = ensureValidMangaBakaToken(appSettings, onSaveSettings)
                val req = Request.Builder()
                    .url("$MANGABAKA_API_BASE/my/library/${binding.remoteSeriesId}")
                    .header("Authorization", "Bearer $validToken")
                    .header("Accept", "application/json")
                    .get()
                    .build()

                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.code == 404) return@runCatching 0
                    if (!resp.isSuccessful) error("MangaBaka pull failed (${resp.code})")
                    val root = json.parseToJsonElement(body).jsonObject
                    val dataObj = root["data"]?.jsonObject ?: root
                    dataObj["progress_chapter"]?.jsonPrimitive?.intOrNull
                        ?: dataObj["progress"]?.jsonPrimitive?.intOrNull
                        ?: 0
                }
            } else {
                0
            }
        }
    }
    private fun normalizeTitle(raw: String): String =
        raw.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    suspend fun findBestAutoMatch(
        trackerId: String,
        titles: List<String>,
        token: String
    ): TrackerSearchHit? {
        val cleanTitles = titles.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanTitles.isEmpty()) return null
        val normalizedTargets = cleanTitles.map { normalizeTitle(it) }.toSet()

        for (query in cleanTitles.take(2)) {
            val hits = searchSeries(trackerId, query, token).getOrNull().orEmpty()
            // 1. Exact normalized match
            val exact = hits.firstOrNull { normalizeTitle(it.title) in normalizedTargets }
            if (exact != null) return exact

            // 2. Prefix/contains match if lengths are reasonably close (avoids binding spinoffs)
            val close = hits.firstOrNull { hit ->
                val normHit = normalizeTitle(hit.title)
                normalizedTargets.any { target ->
                    normHit.isNotEmpty() && target.isNotEmpty() &&
                            (normHit.startsWith(target) || target.startsWith(normHit)) &&
                            kotlin.math.abs(normHit.length - target.length) <= 8
                }
            }
            if (close != null) return close
        }
        return null
    }


}