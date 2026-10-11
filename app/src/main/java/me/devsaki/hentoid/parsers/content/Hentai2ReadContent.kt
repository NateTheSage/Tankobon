package me.devsaki.hentoid.parsers.content

import me.devsaki.hentoid.database.domains.AttributeMap
import me.devsaki.hentoid.database.domains.Content
import me.devsaki.hentoid.enums.Site
import me.devsaki.hentoid.enums.StatusContent

class Hentai2ReadContent : BaseContentParser() {

    override fun update(content: Content, url: String, updateImages: Boolean): Content {
        content.site = Site.HENTAI2READ
        if (url.isEmpty()) return Content(status = StatusContent.IGNORED)
        content.setRawUrl(url)

        content.putAttributes(AttributeMap())
        if (updateImages) {
            content.setImageFiles(emptyList())
            content.qtyPages = 0
        }
        return content
    }
}