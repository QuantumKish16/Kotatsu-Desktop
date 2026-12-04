package com.kishore.kotatsu

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Response
import org.koitharu.kotatsu.parsers.DirectParsersAccess
import org.koitharu.kotatsu.parsers.InternalParsersApi
import org.koitharu.kotatsu.parsers.MangaLoaderContext
import org.koitharu.kotatsu.parsers.ParsersBundle
import org.koitharu.kotatsu.parsers.bitmap.Bitmap
import org.koitharu.kotatsu.parsers.config.ConfigKey
import org.koitharu.kotatsu.parsers.config.MangaSourceConfig
import org.koitharu.kotatsu.parsers.core.ParsersBundleImpl
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.model.ParserMangaSource
import java.io.IOException
import java.util.concurrent.TimeUnit

class DesktopMangaContext : MangaLoaderContext() {

    private val defaultUserAgent =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    // 1. In-memory CookieJar
    override val cookieJar: CookieJar = object : CookieJar {
        private val cookieStore = mutableMapOf<String, List<Cookie>>()

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            cookieStore[url.host] = cookies
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            return cookieStore[url.host].orEmpty()
        }
    }

    // 2. Main OkHttpClient wired to NetworkConfig.smartDns (DoH) & dynamicProxySelector
    override val httpClient: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .dns(NetworkConfig.smartDns)
        .proxySelector(NetworkConfig.dynamicProxySelector)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .addInterceptor { chain ->
        val original = chain.request()
        val isMangaDex = original.url.host.contains("mangadex", ignoreCase = true)
        val builder = original.newBuilder()

        if (isMangaDex) {
            builder
                .header("User-Agent", "Kotatsu/8.0 (Windows NT 10.0; Win64; x64)")
                .header("Accept", "application/json, text/plain, */*")
                .header("Referer", "https://mangadex.org")
                .header("Origin", "https://mangadex.org")
            val cf = NetworkConfig.activeClearanceCookie
            if (cf.isNotBlank()) {
                val cookieVal = if (cf.contains("=")) cf else "cf_clearance=$cf"
                builder.header("Cookie", cookieVal)
            }
        } else {
            builder
                .header("User-Agent", defaultUserAgent)
                .header("Accept", "application/json, text/html;q=0.9, */*;q=0.8")
        }

        val response = chain.proceed(builder.build())
        if (isMangaDex) {
            val peek = response.peekBody(512).string().trimStart()
            if (peek.startsWith("<")) {
                throw IOException(
                    "MangaDex returned HTML [HTTP ${response.code}] — Browser verification active."
                )
            }
        }
        response
    }
        .build()

    // 3. The bundle containing all built-in Kotatsu manga parsers
    @OptIn(InternalParsersApi::class, DirectParsersAccess::class)
    override val parsers: ParsersBundle = ParsersBundleImpl

    override fun getDefaultUserAgent(): String = defaultUserAgent

    // 4. Default configuration provider for each manga source
    override fun getConfig(source: MangaSource): MangaSourceConfig {
        return object : MangaSourceConfig {
            override fun <T> get(key: ConfigKey<T>): T = key.defaultValue
        }
    }

    // 5. JavaScript evaluation stubs
    override suspend fun evaluateJs(script: String): String? = null

    override suspend fun evaluateJs(
        baseUrl: String,
        script: String,
        timeout: Long
    ): String? = null

    // 6. Image unscrambling stubs
    override fun redrawImageResponse(
        response: Response,
        redraw: (image: Bitmap) -> Bitmap
    ): Response = response

    override fun createBitmap(width: Int, height: Int): Bitmap {
        throw NotImplementedError("Bitmap unscrambling not yet implemented on Desktop")
    }

    fun createParser(source: ParserMangaSource) = newParserInstance(source)
}
