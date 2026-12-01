package com.kishore.kotatsu

import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

object NetworkConfig {
    @Volatile
    var activeProxy: Proxy = Proxy.NO_PROXY

    @Volatile
    var activeClearanceCookie: String = ""

    fun applySettings(settings: AppSettings) {
        activeProxy = if (settings.proxyEnabled && settings.proxyHost.isNotBlank() && settings.proxyPort > 0) {
            val type = if (settings.proxyType.equals("SOCKS", ignoreCase = true)) {
                Proxy.Type.SOCKS
            } else {
                Proxy.Type.HTTP
            }
            Proxy(type, java.net.InetSocketAddress(settings.proxyHost.trim(), settings.proxyPort))
        } else {
            Proxy.NO_PROXY
        }
        activeClearanceCookie = settings.mangadexClearanceCookie.trim()
    }

    // Bootstrap client using direct IP addresses so DoH itself never hits ISP DNS!
    private val bootstrapClient = OkHttpClient.Builder().build()

    private val cloudflareDoh = DnsOverHttps.Builder()
        .client(bootstrapClient)
        .url("https://cloudflare-dns.com".toHttpUrl())
        .bootstrapDnsHosts(
            InetAddress.getByName("1.1.1.1"),
            InetAddress.getByName("1.0.0.1")
        )
        .build()

    private val googleDoh = DnsOverHttps.Builder()
        .client(bootstrapClient)
        .url("https://dns.google".toHttpUrl())
        .bootstrapDnsHosts(
            InetAddress.getByName("8.8.8.8"),
            InetAddress.getByName("8.8.4.4")
        )
        .build()

    val smartDns: Dns = object : Dns {
        private val ipRegex = Regex(""""data"\s*:\s*"(\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3})"""")

        private fun queryDohJson(dohUrl: String): List<InetAddress> {
            val req = okhttp3.Request.Builder()
                .url(dohUrl)
                .header("Accept", "application/dns-json")
                .build()
            return bootstrapClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string().orEmpty()
                ipRegex.findAll(body)
                    .mapNotNull { match -> runCatching { InetAddress.getByName(match.groupValues[1]) }.getOrNull() }
                    .toList()
            }
        }

        override fun lookup(hostname: String): List<InetAddress> {
            // Skip DoH if hostname is already a raw IP address
            if (hostname.all { it.isDigit() || it == '.' }) {
                return listOf(InetAddress.getByName(hostname))
            }

            // 1. Try Cloudflare 1.1.1.1 DoH over HTTPS
            runCatching { queryDohJson("https://1.1.1") }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
                ?.let { return it }

            // 2. Try Google 8.8.8.8 DoH over HTTPS
            runCatching { queryDohJson("https://8.8.8") }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
                ?.let { return it }

            // 3. Fallback to OS DNS
            return Dns.SYSTEM.lookup(hostname)
        }
    }


    val dynamicProxySelector = object : ProxySelector() {
        override fun select(uri: URI?): List<Proxy> = listOf(activeProxy)
        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: java.io.IOException?) {}
    }
}
