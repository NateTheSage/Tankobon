package me.devsaki.hentoid.util.network

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import androidx.core.net.toUri
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import timber.log.Timber
import java.util.concurrent.Executors

/**
 * Hendroid : JavaScript-to-app bridges that only the site's own pages can reach
 *
 * WebView.addJavascriptInterface exposes an object to every frame of every page the WebView
 * shows, third-party iframes and ads included. Here the object is only injected into frames
 * whose origin matches the site's domains (WebViewCompat.addWebMessageListener), and only
 * messages from the main frame are acted on.
 *
 * Page side, a bridge is an object named after the bridge, with postMessage(string) and
 * 'message' events. Messages are JSON : { "m": method, "a": [args], "id": optional }
 * When "id" is set, the handler's result is posted back as { "id": id, "r": result }.
 * Handlers run on a background thread, as @JavascriptInterface methods did.
 */
object JsBridge {
    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread(r, "JsBridge").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val HOST_PATTERN =
        Regex("^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$")

    fun interface MessageHandler {
        /**
         * @return Value to send back to the page when it asked for an answer; may be null
         */
        fun onMessage(method: String, args: JSONArray): Any?
    }

    val isSupported: Boolean
        get() = WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)

    /**
     * Origin rules covering the given domains and their subdomains, over HTTPS
     */
    fun originRules(domains: Collection<String>): Set<String> = domains.asSequence()
        .map { it.trim().trimStart('.').removePrefix("www.").lowercase() }
        .filter { HOST_PATTERN.matches(it) }
        .flatMap { sequenceOf("https://$it", "https://*.$it") }
        .toSet()

    /**
     * Domains of the given site URL and of the given domain list
     */
    fun siteDomains(siteUrl: String, domains: Collection<String>): Set<String> {
        val result = domains.toMutableSet()
        siteUrl.toUri().host?.let { result.add(it) }
        return result
    }

    /**
     * Expose a bridge named [name] to the pages of the given origins
     *
     * Must be called before the page that uses it starts loading.
     * @return False if the bridge couldn't be set (no origin, or WebView too old)
     */
    // WEB_MESSAGE_LISTENER is checked first thing; lint doesn't see an early return as a check
    @SuppressLint("RequiresFeature")
    fun add(
        webView: WebView,
        name: String,
        origins: Set<String>,
        handler: MessageHandler
    ): Boolean {
        if (origins.isEmpty()) {
            Timber.w("JsBridge $name : no origin; not set")
            return false
        }
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            Timber.w("JsBridge $name : WebView doesn't support message listeners; not set")
            return false
        }
        WebViewCompat.addWebMessageListener(
            webView, name, origins
        ) { _, message, sourceOrigin, isMainFrame, replyProxy ->
            if (!isMainFrame) {
                Timber.d("JsBridge $name : ignoring message from a subframe of $sourceOrigin")
                return@addWebMessageListener
            }
            val json = try {
                JSONObject(message.data ?: return@addWebMessageListener)
            } catch (e: JSONException) {
                Timber.d(e, "JsBridge $name : unreadable message")
                return@addWebMessageListener
            }
            val method = json.optString("m")
            val args = json.optJSONArray("a") ?: JSONArray()
            val id = if (json.has("id")) json.optString("id") else null
            worker.execute {
                val result = try {
                    handler.onMessage(method, args)
                } catch (t: Throwable) {
                    Timber.w(t, "JsBridge $name.$method failed")
                    null
                }
                if (id != null) mainHandler.post {
                    try {
                        replyProxy.postMessage(
                            JSONObject().put("id", id).put("r", result ?: JSONObject.NULL)
                                .toString()
                        )
                    } catch (e: Exception) {
                        // Page or WebView gone
                        Timber.d(e)
                    }
                }
            }
        }
        return true
    }
}

/**
 * String argument at the given index; empty if absent or null
 */
fun JSONArray.str(index: Int): String = if (isNull(index)) "" else optString(index)
