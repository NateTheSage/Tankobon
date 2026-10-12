package me.devsaki.hentoid.json.sources.h2r

import com.squareup.moshi.JsonClass
import me.devsaki.hentoid.activities.sources.Hentai2ReadActivity.Companion.H2R_DOMAIN_FILTER
import me.devsaki.hentoid.database.domains.Attribute
import me.devsaki.hentoid.database.domains.AttributeMap
import me.devsaki.hentoid.database.domains.Chapter
import me.devsaki.hentoid.database.domains.Content
import me.devsaki.hentoid.enums.AttributeType
import me.devsaki.hentoid.enums.Site
import me.devsaki.hentoid.enums.StatusContent
import me.devsaki.hentoid.parsers.urlsToImageFiles
import me.devsaki.hentoid.util.chapterStr

@JsonClass(generateAdapter = true)
data class H2RContent(
    val props: H2RContentResult
) {
    @JsonClass(generateAdapter = true)
    data class H2RContentResult(
        val book: H2RContentMeta,
        val chapters: List<H2RContentChapter>,
        // Only on reader pages
        val images: List<String>?,
        val avif: List<String>?
    )

    @JsonClass(generateAdapter = true)
    data class H2RContentMeta(
        val id: Long,
        val title: String,
        val url: String,
        val cover: String,
        val type: H2RContentData?,
        val status: H2RContentData?,
        val tags: List<H2RContentData>?,
        val groups: List<H2RContentData>?
    )

    @JsonClass(generateAdapter = true)
    data class H2RContentChapter(
        val id: Long,
        val title: String?,
        val number: String?,
        val url: String
    )

    @JsonClass(generateAdapter = true)
    data class H2RContentData(
        val id: Long?,
        val name: String?,
        val type: String?,
        val label: String?,
        val url: String?,
        val tags: List<H2RContentData>?
    ) {
        val value: String
            get() = label ?: name ?: ""
    }


    val contentId: Long
        get() = props.book.id

    val images: List<String>
        get() = props.images ?: emptyList()

    val avif: List<String>
        get() = props.avif ?: emptyList()

    fun update(content: Content, updateImages: Boolean): Content {
        val meta = props.book
        content.site = Site.HENTAI2READ
        content.title = meta.title
        content.coverImageUrl = meta.cover
        val url = "https://$H2R_DOMAIN_FILTER${meta.url}"
        //TODO ?
        //if (chapterId.isNotEmpty()) url += "/$chapterId"
        content.setRawUrl(url)
        content.uniqueSiteId = meta.id.toString()
        //TODO ?
        //if (chapterId.isNotEmpty()) content.uniqueSiteId += ".$chapterId"

        val attributes = AttributeMap()

        meta.type?.let {
            attributes.add(
                Attribute(
                    AttributeType.CATEGORY,
                    it.value,
                    "https://$H2R_DOMAIN_FILTER${meta.type.url}",
                    Site.HENTAI2READ
                )
            )
        }

        meta.tags?.forEach {
            attributes.add(
                Attribute(
                    AttributeType.TAG,
                    it.value,
                    "https://$H2R_DOMAIN_FILTER${it.url}",
                    Site.HENTAI2READ
                )
            )
        }

        meta.groups?.forEach { g ->
            val attrType = when (g.type) {
                "artist" -> AttributeType.ARTIST
                "language" -> AttributeType.LANGUAGE
                else -> AttributeType.UNDEFINED
            }

            g.tags?.forEach {
                attributes.add(
                    Attribute(
                        attrType,
                        it.value,
                        "https://$H2R_DOMAIN_FILTER${it.url}",
                        Site.HENTAI2READ
                    )
                )
            }
        }

        content.putAttributes(attributes)

        meta.status?.let {
            if (it.value.lowercase() == "completed") content.completed = true
        }

        val chaps = props.chapters.asReversed().mapIndexed { index, ch ->
            val number = ch.number ?: "${index + 1}"
            Chapter(
                uniqueId = ch.id.toString(),
                name = ch.title ?: "$chapterStr $number",
                url = "https://$H2R_DOMAIN_FILTER${ch.url}",
                order = index + 1
            )
        }
        content.setChapters(chaps)

        if (updateImages) {
            val imageUrls = props.images ?: emptyList()
            val imgs = urlsToImageFiles(
                imageUrls,
                "",
                StatusContent.SAVED,
                Site.HENTAI2READ,
                content.coverImageUrl
            )
            content.setImageFiles(imgs)
            content.qtyPages = imgs.count { it.isReadable }
        }

        return content
    }
}