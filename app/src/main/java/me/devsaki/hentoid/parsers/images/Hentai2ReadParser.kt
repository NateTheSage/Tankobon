package me.devsaki.hentoid.parsers.images

import android.content.Context
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.devsaki.hentoid.activities.sources.Hentai2ReadActivity
import me.devsaki.hentoid.core.HentoidApp
import me.devsaki.hentoid.database.domains.Content
import me.devsaki.hentoid.database.domains.ImageFile
import me.devsaki.hentoid.enums.Site
import me.devsaki.hentoid.enums.StatusContent
import me.devsaki.hentoid.json.sources.h2r.H2RContent
import me.devsaki.hentoid.parsers.urlsToImageFiles
import me.devsaki.hentoid.util.Settings
import me.devsaki.hentoid.util.exception.EmptyResultException
import me.devsaki.hentoid.util.jsonToObject
import me.devsaki.hentoid.util.pause
import me.devsaki.hentoid.views.WysiwygBackgroundWebView
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean

class Hentai2ReadParser : BaseImageListParser() {
    private var webview: WysiwygBackgroundWebView? = null

    @OptIn(DelicateCoroutinesApi::class)
    override fun clear() {
        GlobalScope.launch(Dispatchers.Main) {
            webview?.clear()
            webview = null
        }
    }

    private suspend fun initWv(context: Context) {
        if (null == webview) {
            withContext(Dispatchers.Main) {
                webview = WysiwygBackgroundWebView(
                    context,
                    Hentai2ReadActivity.Hentai2ReadParseWebClient()
                )
            }
        }
    }

    suspend fun parseContent(
        context: Context,
        url: String,
        content: Content,
        updateImages: Boolean
    ) {
        parseH2R(context, url)?.update(content, updateImages)
            ?: throw EmptyResultException("Unable to detect page")
    }

    override fun parseImages(content: Content): List<String> {
        // We won't use that as parseImageListImpl is overriden directly
        return emptyList()
    }

    @OptIn(DelicateCoroutinesApi::class)
    @Throws(Exception::class)
    override fun parseImageListImpl(
        onlineContent: Content,
        storedContent: Content?
    ): List<ImageFile> {
        val context = HentoidApp.getInstance()
        val result = ArrayList<ImageFile>()

        val coverUrl = onlineContent.coverImageUrl
        if (coverUrl.isNotEmpty() && Settings.isThumbSeparateFile(Site.HENTAI2READ))
            result.add(ImageFile.newThumb(coverUrl, StatusContent.SAVED))

        progressStart(onlineContent)
        val done = AtomicBoolean(false)
        GlobalScope.launch(Dispatchers.IO) {
            val chapters = onlineContent.chaptersList
            var currentOrder = 1
            chapters.forEachIndexed { index, ch ->
                parseH2R(context, ch.url)?.let {
                    result.addAll(
                        urlsToImageFiles(
                            it.images,
                            onlineContent.downloadRange,
                            currentOrder,
                            StatusContent.SAVED,
                            999,
                            ch
                        )
                    )
                    currentOrder = result.count() + 1
                }
                progressPlus((index + 1) * 1f / chapters.size)
            }
            done.set(true)
        }
        while (!done.get()) pause(250)
        progressComplete()
        return result
    }

    private suspend fun parseH2R(context: Context, url: String): H2RContent? {
        initWv(context)

        Timber.d("Loading page : $url")
        webview?.loadUrlBlocking(url, 0, processHalted, true)?.let { res ->
            Timber.d("Document loaded !")
            res.doc?.let { doc ->
                doc.select("body script").forEach {
                    var str = it.toString()
                    if (str.contains("Book\\/Show") || str.contains("Reader\\/Show")) {
                        val braceFirst = str.indexOf('{')
                        val braceLast = str.lastIndexOf('}')
                        str = str.substring(braceFirst, braceLast + 1).replace("\\/", "/")
                        return jsonToObject(str, H2RContent::class.java)
                    }
                }
            }
        }
        return null
    }
}