package me.devsaki.hentoid.database.domains

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Ignore
import androidx.room.PrimaryKey
import me.devsaki.hentoid.database.relation.ToMany
import me.devsaki.hentoid.database.relation.ToOne
import me.devsaki.hentoid.database.safeReach
import me.devsaki.hentoid.util.hash64
import java.util.Objects

@Entity(tableName = "chapter")
data class Chapter(
    @PrimaryKey(autoGenerate = true)
    var id: Long = 0,
    @ColumnInfo(name = "orderIndex")
    var order: Int = -1,
    var url: String = "",
    var name: String = "",
    var uniqueId: String = "",
    var uploadDate: Long = 0,
    // Same feature as Content.downloadRange
    var downloadRange: String = ""
) {
    @ColumnInfo(name = "contentId", index = true)
    var dbContentId: Long = 0

    @Ignore
    var content: ToOne<Content> = ToOne(this, Content::class.java, { dbContentId }, { dbContentId = it })

    // Number of pages (download-time only)
    @Ignore
    var nbPages = 0
    @Ignore
    val imageFiles: ToMany<ImageFile> = ToMany(this, "Chapter.imageFiles", ImageFile::class.java)

    @Ignore
    constructor(
        order: Int,
        url: String,
        name: String,
        uniqueId: String,
        downloadRange: String = ""
    ) : this(
        id = 0,
        order = order,
        url = url,
        name = name,
        uniqueId = uniqueId,
        downloadRange = downloadRange
    )

    @Ignore
    constructor(chapter: Chapter) : this(
        id = chapter.id,
        order = chapter.order,
        url = chapter.url,
        name = chapter.name,
        uniqueId = chapter.uniqueId,
        uploadDate = chapter.uploadDate,
        downloadRange = chapter.downloadRange
    )

    // NB : Doesn't work when Content is not linked
    fun populateUniqueId() {
        val c = linkedContent
        if (c != null) {
            this.uniqueId = c.uniqueSiteId + "-" + order
        } else {
            this.uniqueId = order.toString()
        }
    }

    fun setContentId(contentId: Long): Chapter {
        content.targetId = contentId
        return this
    }

    fun setContent(content: Content) {
        this.content.target = content
    }

    val contentId: Long
        get() = content.targetId

    val imageList: List<ImageFile>
        get() = imageFiles.safeReach(this)

    val readableImageFiles: List<ImageFile>
        get() = imageList.filter(ImageFile::isReadable)

    val linkedContent: Content?
        get() = content.safeReach(this)

    fun setImageFiles(imageFiles: List<ImageFile>?) {
        // We do want to compare array references, not content
        if (imageFiles != null && imageFiles !== this.imageFiles) {
            this.imageFiles.clear()
            this.imageFiles.addAll(imageFiles)
        }
    }

    fun removeImageFile(img: ImageFile) {
        imageFiles.remove(img)
    }

    fun addImageFile(img: ImageFile) {
        imageFiles.add(img)
    }

    fun addImageFiles(img: Collection<ImageFile>) {
        imageFiles.addAll(img)
    }

    fun clearImageFiles() {
        imageFiles.clear()
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        val chapter = other as Chapter
        return id == chapter.id && order == chapter.order && url == chapter.url && name == chapter.name
    }

    override fun hashCode(): Int {
        // Must be an int32, so we're bound to use Objects.hash
        return Objects.hash(id, order, url, name)
    }

    fun uniqueHash(): Long {
        return hash64("$id.$order.$url.$name".toByteArray())
    }
}