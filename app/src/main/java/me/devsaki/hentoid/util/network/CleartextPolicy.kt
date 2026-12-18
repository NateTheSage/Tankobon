package me.devsaki.hentoid.util.network

import me.devsaki.hentoid.util.Settings
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import timber.log.Timber
import java.io.IOException
import java.net.InetAddress

/**
 * Hendroid : no cleartext (HTTP) for the content the app fetches by itself from the internet
 *
 * Images, archives and metadata are parsed by native decoders; over HTTP anyone on the network
 * path could swap them. The app still needs HTTP for servers on the local network (typically
 * LANraragi), so the manifest keeps allowing cleartext and the policy is applied here :
 * - [upgradeInterceptor] (application interceptor) rewrites http:// requests to https://
 * - [blockInterceptor] (network interceptor) refuses any cleartext request that remains,
 *   e.g. a redirect from HTTPS to HTTP
 *
 * The in-app browser (WebView) isn't affected : it's a browser and shows the URLs it loads.
 */
object CleartextPolicy {

    val upgradeInterceptor = Interceptor { chain ->
        val request = chain.request()
        val url = request.url
        if (url.isHttps || isCleartextAllowed(url)) chain.proceed(request)
        else {
            Timber.d("Upgrading to HTTPS : ${url.host}")
            chain.proceed(request.newBuilder().url(url.newBuilder().scheme("https").build()).build())
        }
    }

    val blockInterceptor = Interceptor { chain ->
        val url = chain.request().url
        if (!url.isHttps && !isCleartextAllowed(url))
            throw IOException("Cleartext request blocked : ${url.host}")
        chain.proceed(chain.request())
    }

    fun isCleartextAllowed(url: HttpUrl): Boolean =
        isLocalHost(url.host) || isLrrHost(url.host)

    private fun isLrrHost(host: String): Boolean {
        val endpoint = Settings.lrrEndpoint.trim()
        if (endpoint.isEmpty()) return false
        val withScheme = if (endpoint.startsWith("http")) endpoint else "http://$endpoint"
        return withScheme.toHttpUrlOrNull()?.host.equals(host, true)
    }

    /**
     * True for loopback, private (RFC 1918 / RFC 4193), link-local and mDNS (.local) hosts
     */
    internal fun isLocalHost(host: String): Boolean {
        val h = host.lowercase().trim('[', ']')
        if (h == "localhost" || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home.arpa"))
            return true
        if (!isIpLiteral(h)) return false // Don't resolve names here
        return try {
            val address = InetAddress.getByName(h)
            address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress
                    || isUniqueLocalIpv6(address.address)
        } catch (_: Exception) {
            false
        }
    }

    private fun isIpLiteral(h: String) =
        h.contains(':') || h.matches(Regex("^[0-9]{1,3}(\\.[0-9]{1,3}){3}$"))

    private fun isUniqueLocalIpv6(bytes: ByteArray) =
        bytes.size == 16 && (bytes[0].toInt() and 0xFE) == 0xFC
}
