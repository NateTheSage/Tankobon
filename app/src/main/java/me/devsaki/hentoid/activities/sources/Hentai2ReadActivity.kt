package me.devsaki.hentoid.activities.sources

import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import me.devsaki.hentoid.database.domains.Content
import me.devsaki.hentoid.enums.Site
import me.devsaki.hentoid.enums.StatusContent
import me.devsaki.hentoid.parsers.images.Hentai2ReadParser
import me.devsaki.hentoid.util.pause
import me.devsaki.hentoid.views.WysiwygBackgroundWebView
import org.jsoup.nodes.Document
import timber.log.Timber
import java.util.regex.Pattern

class Hentai2ReadActivity : BaseBrowserActivity() {

    companion object {
        const val H2R_GALLERY = "//hentai2read.com/[\\w\\-]+/[\\w\\-]+$"

        const val H2R_DOMAIN = "hentai2read.com"
        private val GALLERY_FILTER = arrayOf(H2R_GALLERY)

        val H2R_CHAPTER = H2R_GALLERY.replace("$", "") + "/[%\\w\\-._]+(/page-[%\\w\\-_]+)?$"
        val H2R_CHAPTER_PATTERN: Pattern by lazy { Pattern.compile(H2R_CHAPTER) }

        private val REMOVABLE_ELEMENTS =
            arrayOf("div[data-refresh]", ".js-rotating") // iframe[src*=ads]

//        private val JS_WHITELIST = arrayOf("/js/ads.js", "consent-", "announcements-","reader-ads-") // First one is a trap :O
        private val JS_WHITELIST = arrayOf("$H2R_DOMAIN/build/assets", "$H2R_DOMAIN/js")
        private val JS_CONTENT_BLACKLIST = arrayOf("popunder")
        private val JS_BLACKLIST = arrayOf("/media/spots/")
    }


    override fun getStartSite(): Site {
        return Site.HENTAI2READ
    }

    override fun createWebClient(): CustomWebViewClient {
        val client = Hentai2ReadWebClient(getStartSite(), GALLERY_FILTER, this)
        client.restrictTo(H2R_DOMAIN)
        client.addRemovableElements(*REMOVABLE_ELEMENTS)
        client.addJsContentBlacklist(*JS_CONTENT_BLACKLIST)
        client.adBlocker.addToJsUrlWhitelist(*JS_WHITELIST)
        client.adBlocker.addToUrlBlacklist(*JS_BLACKLIST)
        return client
    }

    private open inner class Hentai2ReadWebClient(
        site: Site,
        filter: Array<String>,
        activity: BrowserActivity
    ) : CustomWebViewClient(site, filter, activity) {
        init {
            setCustomHtmlRewriter { processDoc(it) }
        }

        override fun shouldInterceptRequest(
            view: WebView,
            request: WebResourceRequest
        ): WebResourceResponse? {
            val url = request.url.toString()
            if ((isMarkDownloaded() || isMarkMerged() || isMarkBlockedTags() || isMarkQueued()) && url.contains(
                    "galleryblock"
                )
            ) { // Process book blocks to mark existing ones
                val result = parseResponse(
                    url, request.requestHeaders,
                    analyzeForDownload = false,
                    quickDownload = false
                )
                return result ?: sendRequest(request)
            }
            return super.shouldInterceptRequest(view, request)
        }

        override fun processContent(
            content: Content,
            url: String,
            quickDownload: Boolean
        ): Content {
            // Wait until the page's resources are all loaded
            if (!quickDownload) {
                Timber.v(">> H2R : not loading ! %s", url)
                while (!isLoading()) pause(20)
                Timber.v(">> H2R : loading %s", url)
                while (isLoading()) pause(100)
                Timber.v(">> H2R : done")
            }
            val parser = Hentai2ReadParser()
            content.status = StatusContent.UNHANDLED_ERROR
            lifecycleScope.launch(Dispatchers.Default) {
                try {
                    parser.parseContent(applicationContext, url, content, false)
                    content.status = StatusContent.SAVED
                } catch (e: Exception) {
                    Timber.i(e)
                    content.status = StatusContent.IGNORED
                }
            }
            // TODO failsafe
            while (StatusContent.UNHANDLED_ERROR == content.status) pause(100)
            return super.processContent(content, url, quickDownload)
        }

        protected fun processDoc(doc: Document) {
            for (e in doc.select("script")) {
                if (e.hasAttr("async") || e.attr("data-cfasync")
                        .equals("false", ignoreCase = true)
                ) {
                    Timber.d("Removing script %s", e.toString())
                    e.remove()
                }
            }
            for (e in doc.select("head style")) {
                if (e.data().trim().isNotEmpty()) {
                    Timber.d("Removing style %s", e.toString())
                    e.remove()
                }
            }
        }
    }

    class Hentai2ReadParseWebClient : CustomWebViewClient {
        constructor() : super(Site.HENTAI2READ, arrayOf(H2R_GALLERY, H2R_CHAPTER)) {
            setJsStartupScripts("wysiwyg_parser.js")
            addJsReplacement($$"$interface", WysiwygBackgroundWebView.interfaceName)
            addJsReplacement($$"$fun", WysiwygBackgroundWebView.FUNCTION_NAME)
            addJsReplacement($$"$selector", "html")
            addJsReplacement($$"$force_page", "false")
        }

        internal constructor(activity: BrowserActivity)
                : super(Site.HENTAI2READ, arrayOf(H2R_GALLERY, H2R_CHAPTER), activity)
    }
}